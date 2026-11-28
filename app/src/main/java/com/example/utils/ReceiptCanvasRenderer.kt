package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AppFontOption
import com.example.data.local.CompanySettings
import com.example.domain.receipts.ReceiptDocumentData
import com.example.domain.receipts.ReceiptExportQuality
import com.example.domain.receipts.ReceiptSectionBlock
import com.example.domain.receipts.ReceiptTemplateType
import java.io.File
import java.io.FileOutputStream

object ReceiptCanvasRenderer {

    private const val PDF_PAGE_WIDTH = 595f
    private const val PDF_MARGIN = 28f

    data class Fonts(val regular: Typeface, val bold: Typeface)

    fun resolveFonts(context: Context, settings: CompanySettings): Fonts {
        val option = AppFontOption.fromKey(settings.appFontKey)
        val base = runCatching {
            when (option) {
                AppFontOption.TAJAWAL -> ResourcesCompat.getFont(context, R.font.tajawal)
                AppFontOption.ALMARAI -> ResourcesCompat.getFont(context, R.font.almarai)
                AppFontOption.READEX_PRO -> ResourcesCompat.getFont(context, R.font.readex_pro)
                AppFontOption.AMIRI -> ResourcesCompat.getFont(context, R.font.amiri)
                AppFontOption.SAUDI -> ResourcesCompat.getFont(context, R.font.saudi)
                AppFontOption.CUSTOM -> {
                    val file = File(settings.customFontPath)
                    if (settings.customFontPath.isNotBlank() && file.exists()) {
                        Typeface.createFromFile(file)
                    } else {
                        ResourcesCompat.getFont(context, R.font.cairo)
                    }
                }
                AppFontOption.SYSTEM -> Typeface.DEFAULT
                AppFontOption.CAIRO -> ResourcesCompat.getFont(context, R.font.cairo)
            }
        }.getOrNull() ?: runCatching {
            ResourcesCompat.getFont(context, R.font.cairo)
        }.getOrNull() ?: Typeface.DEFAULT

        val bold = runCatching {
            when (option) {
                AppFontOption.TAJAWAL -> ResourcesCompat.getFont(context, R.font.tajawal_bold)
                AppFontOption.ALMARAI -> ResourcesCompat.getFont(context, R.font.almarai_bold)
                AppFontOption.READEX_PRO -> ResourcesCompat.getFont(context, R.font.readex_pro_bold)
                AppFontOption.AMIRI -> ResourcesCompat.getFont(context, R.font.amiri_bold)
                AppFontOption.SAUDI -> ResourcesCompat.getFont(context, R.font.saudi_bold)
                AppFontOption.CAIRO -> ResourcesCompat.getFont(context, R.font.cairo_bold)
                else -> Typeface.create(base, Typeface.BOLD)
            }
        }.getOrNull() ?: runCatching { Typeface.create(base, Typeface.BOLD) }.getOrDefault(base)

        return Fonts(regular = base, bold = bold)
    }

    fun renderToPdfFile(
        context: Context,
        settings: CompanySettings,
        data: ReceiptDocumentData,
        outputFile: File
    ): File {
        val fonts = resolveFonts(context, settings)
        val logoBitmap = if (data.showLogo && data.logoPath.isNotBlank()) {
            loadSafeBitmap(data.logoPath)
        } else null

        val cardWidth = when (data.templateType) {
            ReceiptTemplateType.MOBILE_VERTICAL -> 410f
            else -> PDF_PAGE_WIDTH - PDF_MARGIN * 2f
        }
        val measuredHeight = measureAndDraw(
            canvas = null,
            data = data,
            fonts = fonts,
            logoBitmap = logoBitmap,
            cardLeft = 0f,
            cardTop = 0f,
            cardWidth = cardWidth
        )
        val pageHeight = (measuredHeight + PDF_MARGIN * 2f).toInt().coerceAtLeast(560)
        val cardLeft = (PDF_PAGE_WIDTH - cardWidth) / 2f

        val pdfDocument = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PDF_PAGE_WIDTH.toInt(), pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            page.canvas.drawColor(Color.WHITE)
            measureAndDraw(
                canvas = page.canvas,
                data = data,
                fonts = fonts,
                logoBitmap = logoBitmap,
                cardLeft = cardLeft,
                cardTop = PDF_MARGIN,
                cardWidth = cardWidth
            )
            pdfDocument.finishPage(page)
            FileOutputStream(outputFile).use { out ->
                pdfDocument.writeTo(out)
            }
        } finally {
            pdfDocument.close()
        }
        return outputFile
    }

    fun renderToImageFile(
        context: Context,
        settings: CompanySettings,
        data: ReceiptDocumentData,
        outputFile: File,
        asJpeg: Boolean = false
    ): File {
        val bitmap = renderToBitmap(context, settings, data, data.exportQuality)
        try {
            FileOutputStream(outputFile).use { out ->
                val format = if (asJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
                val quality = if (asJpeg) data.exportQuality.jpegQuality else 100
                bitmap.compress(format, quality, out)
            }
        } finally {
            bitmap.recycle()
        }
        return outputFile
    }

    fun renderToBitmap(
        context: Context,
        settings: CompanySettings,
        data: ReceiptDocumentData,
        quality: ReceiptExportQuality = data.exportQuality
    ): Bitmap {
        val fonts = resolveFonts(context, settings)
        val logoBitmap = if (data.showLogo && data.logoPath.isNotBlank()) {
            loadSafeBitmap(data.logoPath)
        } else null

        val logicalCardWidth = when (data.templateType) {
            ReceiptTemplateType.MOBILE_VERTICAL -> 420f
            else -> 540f
        }
        val logicalPad = 24f
        val logicalTotalWidth = logicalCardWidth + logicalPad * 2f
        val logicalCardHeight = measureAndDraw(
            canvas = null,
            data = data,
            fonts = fonts,
            logoBitmap = logoBitmap,
            cardLeft = logicalPad,
            cardTop = logicalPad,
            cardWidth = logicalCardWidth
        )
        val logicalTotalHeight = logicalCardHeight + logicalPad * 2f

        val targetWidth = quality.imageWidthPx.coerceIn(720, 2600)
        val scale = targetWidth.toFloat() / logicalTotalWidth
        val targetHeight = (logicalTotalHeight * scale).toInt().coerceAtLeast(600)

        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#F1F5F9"))
        canvas.scale(scale, scale)
        measureAndDraw(
            canvas = canvas,
            data = data,
            fonts = fonts,
            logoBitmap = logoBitmap,
            cardLeft = logicalPad,
            cardTop = logicalPad,
            cardWidth = logicalCardWidth
        )
        return bitmap
    }

    private fun measureAndDraw(
        canvas: Canvas?,
        data: ReceiptDocumentData,
        fonts: Fonts,
        logoBitmap: Bitmap?,
        cardLeft: Float,
        cardTop: Float,
        cardWidth: Float
    ): Float = when (data.templateType) {
        ReceiptTemplateType.EXECUTIVE_PROFESSIONAL -> drawExecutiveProfessional(
            canvas, data, fonts, logoBitmap, cardLeft, cardTop, cardWidth
        )
        ReceiptTemplateType.MODERN_FINANCIAL -> drawModernFinancial(
            canvas, data, fonts, logoBitmap, cardLeft, cardTop, cardWidth
        )
        ReceiptTemplateType.MOBILE_VERTICAL -> drawMobileVertical(
            canvas, data, fonts, logoBitmap, cardLeft, cardTop, cardWidth
        )
    }

    // =========================================================================
    // TEMPLATE 1: EXECUTIVE PROFESSIONAL
    // =========================================================================
    private fun drawExecutiveProfessional(
        canvas: Canvas?,
        data: ReceiptDocumentData,
        fonts: Fonts,
        logoBitmap: Bitmap?,
        cardLeft: Float,
        cardTop: Float,
        cardWidth: Float
    ): Float {
        val slateDark = Color.parseColor("#1E293B")
        val goldAccent = Color.parseColor("#B45309")
        val parchmentBg = Color.parseColor("#FFFDF9")
        val warmGoldFill = Color.parseColor("#FEF3C7")
        val borderLight = Color.parseColor("#E2E8F0")
        val mutedText = Color.parseColor("#64748B")
        val darkText = Color.parseColor("#0F172A")
        val isRtl = data.formatting.isRtl
        val f = data.formatting

        val innerPad = 18f
        val contentLeft = cardLeft + innerPad
        val contentW = cardWidth - innerPad * 2f

        val officePaint = textPaint(darkText, 15.5f, fonts.bold)
        val metaPaint = textPaint(Color.parseColor("#475569"), 9.5f, fonts.regular)
        val badgeGoldPaint = textPaint(warmGoldFill, 9.5f, fonts.bold)
        val badgeWhitePaint = textPaint(Color.WHITE, 11.5f, fonts.bold)
        val labelPaint = textPaint(mutedText, 10f, fonts.regular)
        val valPaint = textPaint(darkText, 10.5f, fonts.bold)
        val amountCaptionPaint = textPaint(goldAccent, 9.5f, fonts.bold)
        val amountHugePaint = textPaint(slateDark, 21f, fonts.bold)
        val wordsPaint = textPaint(Color.parseColor("#78350F"), 10f, fonts.bold)
        val notePaint = textPaint(Color.parseColor("#334155"), 9.5f, fonts.regular)

        var y = cardTop + innerPad

        // Draw frame in second pass? Wait: on PDF/Bitmap we need frame height FIRST.
        // We support measuring pass (canvas == null) then drawing pass where height is computed cleanly!
        val totalHeightMeasureOnly = if (canvas != null) {
            measureExecutiveHeight(data, fonts, logoBitmap, cardWidth)
        } else 0f

        if (canvas != null) {
            val outerRect = RectF(cardLeft, cardTop, cardLeft + cardWidth, cardTop + totalHeightMeasureOnly)
            canvas.drawRoundRect(outerRect, 14f, 14f, fillPaint(parchmentBg))
            canvas.drawRoundRect(outerRect, 14f, 14f, strokePaint(slateDark, 2.2f))
            val innerRect = RectF(cardLeft + 5f, cardTop + 5f, cardLeft + cardWidth - 5f, cardTop + totalHeightMeasureOnly - 5f)
            canvas.drawRoundRect(innerRect, 10f, 10f, strokePaint(Color.argb(170, 180, 83, 9), 1f))
        }

        data.orderedSections.forEach { section ->
            when (section) {
                ReceiptSectionBlock.HEADER_BRANDING -> {
                    val badgeW = 136f
                    val logoSize = if (data.showLogo) 46f else 0f
                    val logoGap = if (data.showLogo) 10f else 0f
                    val textW = (contentW - badgeW - logoSize - logoGap - 12f).coerceAtLeast(140f)

                    val officeLayout = staticLayout(data.officeName, officePaint, textW, isRtl)
                    val metaText = listOfNotNull(
                        data.crNumber.takeIf { it.isNotBlank() }?.let { "${f.label("س.ت", "CR")}: $it" },
                        data.vatNumber.takeIf { it.isNotBlank() }?.let { "${f.label("ر.ض", "VAT")}: $it" },
                        data.officePhone.takeIf { it.isNotBlank() },
                        data.officeAddress.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    val metaLayout = if (metaText.isNotBlank()) staticLayout(metaText, metaPaint, textW, isRtl) else null

                    val voucherTitleLayout = staticLayout(data.receiptTitle, badgeGoldPaint, badgeW - 14f, isRtl, Layout.Alignment.ALIGN_CENTER)
                    val voucherNoLayout = staticLayout(data.receiptNumber, badgeWhitePaint, badgeW - 14f, isRtl, Layout.Alignment.ALIGN_CENTER)
                    val badgeH = voucherTitleLayout.height + voucherNoLayout.height + 16f
                    val infoH = officeLayout.height + (metaLayout?.let { it.height + 3f } ?: 0f)
                    val rowH = maxOf(logoSize, infoH, badgeH)

                    if (canvas != null) {
                        val badgeLeft = if (isRtl) contentLeft else contentLeft + contentW - badgeW
                        val badgeRect = RectF(badgeLeft, y, badgeLeft + badgeW, y + badgeH)
                        canvas.drawRoundRect(badgeRect, 8f, 8f, fillPaint(slateDark))
                        drawStatic(canvas, voucherTitleLayout, badgeLeft + 7f, y + 6f)
                        drawStatic(canvas, voucherNoLayout, badgeLeft + 7f, y + 8f + voucherTitleLayout.height)

                        val brandEdgeRight = if (isRtl) contentLeft + contentW else contentLeft + contentW - badgeW - 12f
                        if (data.showLogo) {
                            val lLeft = if (isRtl) brandEdgeRight - logoSize else contentLeft
                            drawLogoOrMonogram(canvas, logoBitmap, data.officeName, fonts, lLeft, y, logoSize, slateDark, warmGoldFill)
                        }
                        val tLeft = if (isRtl) {
                            brandEdgeRight - logoSize - logoGap - textW
                        } else {
                            contentLeft + logoSize + logoGap
                        }
                        drawStatic(canvas, officeLayout, tLeft, y)
                        metaLayout?.let {
                            drawStatic(canvas, it, tLeft, y + officeLayout.height + 3f)
                        }
                        canvas.drawLine(
                            contentLeft,
                            y + rowH + 8f,
                            contentLeft + contentW,
                            y + rowH + 8f,
                            strokePaint(Color.argb(140, 180, 83, 9), 1.4f)
                        )
                    }
                    y += rowH + 18f
                }

                ReceiptSectionBlock.AMOUNT_HIGHLIGHT -> {
                    val captionL = staticLayout(f.label("المبلغ المستلم", "VOUCHER AMOUNT"), amountCaptionPaint, contentW - 120f, isRtl)
                    val amountL = staticLayout(data.amountFormatted, amountHugePaint, contentW - 120f, isRtl)
                    val wordsL = if (data.amountInWords.isNotBlank()) {
                        staticLayout("${f.label("فقط وقدره:", "Amount in Words:")} ${data.amountInWords}", wordsPaint, contentW - 36f, isRtl)
                    } else null
                    val boxH = 12f + captionL.height + 3f + amountL.height +
                        (wordsL?.let { it.height + 18f } ?: 8f)

                    if (canvas != null) {
                        val rect = RectF(contentLeft, y, contentLeft + contentW, y + boxH)
                        canvas.drawRoundRect(rect, 10f, 10f, fillPaint(Color.parseColor("#F8FAFC")))
                        canvas.drawRoundRect(rect, 10f, 10f, strokePaint(Color.argb(120, 180, 83, 9), 1f))
                        val textLeft = if (isRtl) contentLeft + 108f else contentLeft + 12f
                        drawStatic(canvas, captionL, textLeft, y + 10f)
                        drawStatic(canvas, amountL, textLeft, y + 13f + captionL.height)
                        val pillLeft = if (isRtl) contentLeft + 12f else contentLeft + contentW - 102f
                        drawStatusPill(canvas, data.statusText, data.isPaid, data.isOverdue, fonts, pillLeft, y + 14f, 90f, isRtl)
                        if (wordsL != null) {
                            val wy = y + 18f + captionL.height + amountL.height
                            val wRect = RectF(contentLeft + 10f, wy, contentLeft + contentW - 10f, wy + wordsL.height + 10f)
                            canvas.drawRoundRect(wRect, 6f, 6f, fillPaint(Color.argb(150, 254, 243, 199)))
                            drawStatic(canvas, wordsL, contentLeft + 18f, wy + 5f)
                        }
                    }
                    y += boxH + 10f
                }

                ReceiptSectionBlock.PARTIES_AND_PROPERTY -> if (data.hasPartiesData) {
                    val rows = buildList {
                        if (data.tenantName.isNotBlank()) add(f.label("المستأجر / الدافع", "Received From") to data.tenantName)
                        if (data.tenantPhone.isNotBlank()) add(f.label("رقم الجوال", "Phone") to data.tenantPhone)
                        if (data.contractNumber.isNotBlank()) add(f.label("رقم العقد", "Contract No.") to data.contractNumber)
                        val propText = listOfNotNull(
                            data.propertyName.takeIf { it.isNotBlank() },
                            data.propertyAddress.takeIf { it.isNotBlank() }
                        ).joinToString(" — ")
                        if (propText.isNotBlank()) add(f.label("العقار والعنوان", "Property & Address") to propText)
                        if (data.unitNumbersText.isNotBlank()) add(f.label("الوحدة / الوحدات", "Unit(s)") to data.unitNumbersText)
                    }
                    y += drawKeyValueBox(canvas, rows, contentLeft, y, contentW, isRtl, labelPaint, valPaint, Color.WHITE, borderLight) + 10f
                }

                ReceiptSectionBlock.PAYMENT_BREAKDOWN -> {
                    val rows = buildList {
                        add(f.label("بيان السند", "Category") to data.categoryText)
                        if (data.paymentMethodText.isNotBlank()) add(f.label("طريقة التحصيل", "Method") to data.paymentMethodText)
                        add(f.label("تاريخ الاستحقاق", "Due Date") to data.dueDateText)
                        if (data.paymentDateText.isNotBlank()) add(f.label("تاريخ التحصيل", "Paid Date") to data.paymentDateText)
                        if (data.issuedByName.isNotBlank()) add(f.label("الموظف / المُصدر", "Issued By") to data.issuedByName)
                        data.vatBreakdown?.let { vat ->
                            add(vat.subtotalLabel to vat.subtotalFormatted)
                            add(vat.vatRateLabel to vat.vatAmountFormatted)
                        }
                    }
                    y += drawKeyValueBox(canvas, rows, contentLeft, y, contentW, isRtl, labelPaint, valPaint, Color.WHITE, borderLight) + 8f
                    if (data.paymentLineItems.isNotEmpty()) {
                        y += drawBreakdownTableBox(
                            canvas = canvas,
                            data = data,
                            left = contentLeft,
                            top = y,
                            width = contentW,
                            isRtl = isRtl,
                            fonts = fonts,
                            accentColor = goldAccent,
                            headerBg = Color.parseColor("#F8FAFC"),
                            borderColor = borderLight
                        ) + 10f
                    }
                }

                ReceiptSectionBlock.INSTALLMENT_AND_BALANCE -> if (data.hasInstallmentOrBalanceData) {
                    val chips = buildList {
                        if (data.installmentLabel.isNotBlank()) add(Triple(data.installmentLabel, Color.parseColor("#EEF2FF"), Color.parseColor("#3730A3")))
                        if (data.remainingBalanceFormatted.isNotBlank()) add(Triple("${f.label("المتبقي:", "Balance:")} ${data.remainingBalanceFormatted}", Color.parseColor("#FFF7ED"), Color.parseColor("#9A3412")))
                    }
                    val eachW = if (chips.size == 2) (contentW - 8f) / 2f else contentW
                    val maxH = chips.maxOf { (text, _, fg) ->
                        staticLayout(text, textPaint(fg, 10f, fonts.bold), eachW - 16f, isRtl).height + 14f
                    }
                    if (canvas != null) {
                        chips.forEachIndexed { idx, (text, bg, fg) ->
                            val x = if (isRtl && chips.size == 2) {
                                contentLeft + (1 - idx) * (eachW + 8f)
                            } else {
                                contentLeft + idx * (eachW + 8f)
                            }
                            val rect = RectF(x, y, x + eachW, y + maxH)
                            canvas.drawRoundRect(rect, 8f, 8f, fillPaint(bg))
                            canvas.drawRoundRect(rect, 8f, 8f, strokePaint(fg, 0.7f))
                            val l = staticLayout(text, textPaint(fg, 10f, fonts.bold), eachW - 16f, isRtl)
                            drawStatic(canvas, l, x + 8f, y + 7f)
                        }
                    }
                    y += maxH + 10f
                }

                ReceiptSectionBlock.NOTES_AND_FOOTER -> if (data.hasNotesOrFooterData) {
                    if (data.notesText.isNotBlank()) {
                        val nl = staticLayout("${f.label("ملاحظات:", "Notes:")} ${data.notesText}", notePaint, contentW - 16f, isRtl)
                        val nh = nl.height + 14f
                        if (canvas != null) {
                            val nr = RectF(contentLeft, y, contentLeft + contentW, y + nh)
                            canvas.drawRoundRect(nr, 8f, 8f, fillPaint(Color.parseColor("#F8FAFC")))
                            canvas.drawRoundRect(nr, 8f, 8f, strokePaint(borderLight, 1f))
                            drawStatic(canvas, nl, contentLeft + 8f, y + 7f)
                        }
                        y += nh + 6f
                    }
                    if (data.footerNote.isNotBlank()) {
                        val fl = staticLayout(data.footerNote, textPaint(mutedText, 8.8f, fonts.regular), contentW, isRtl, Layout.Alignment.ALIGN_CENTER)
                        if (canvas != null) drawStatic(canvas, fl, contentLeft, y)
                        y += fl.height + 8f
                    }
                }

                ReceiptSectionBlock.QR_AND_SIGNATURES -> if (data.showQrCode || data.showSignature) {
                    val qrSize = if (data.showQrCode) 68f else 0f
                    val sigAreaW = contentW - (if (data.showQrCode) qrSize + 14f else 0f)
                    val rowH = maxOf(qrSize + 14f, 66f)
                    if (canvas != null) {
                        val qrX = if (isRtl) contentLeft else contentLeft + contentW - qrSize
                        if (data.showQrCode) {
                            drawQrBox(canvas, data, qrX, y, qrSize, slateDark)
                            val verifyL = staticLayout(f.label("تحقق QR", "Verify"), textPaint(mutedText, 8f, fonts.regular), qrSize, isRtl, Layout.Alignment.ALIGN_CENTER)
                            drawStatic(canvas, verifyL, qrX, y + qrSize + 2f)
                        }
                        if (data.showSignature) {
                            val sigStart = if (isRtl && data.showQrCode) contentLeft + qrSize + 14f else contentLeft
                            val colW = (sigAreaW - 14f) / 2f
                            drawSignatureBlock(
                                canvas = canvas,
                                title = f.label("توقيع المُحصل", "Collector Signature"),
                                subtitle = data.issuedByName.ifBlank { data.officeName },
                                leftX = sigStart,
                                topY = y + 8f,
                                width = colW,
                                fonts = fonts,
                                isRtl = isRtl
                            )
                            drawSignatureBlock(
                                canvas = canvas,
                                title = f.label("الختم الرسمي", "Official Stamp"),
                                subtitle = f.label("معتمد إلكترونياً", "Electronically Verified"),
                                leftX = sigStart + colW + 14f,
                                topY = y + 8f,
                                width = colW,
                                fonts = fonts,
                                isRtl = isRtl
                            )
                        }
                    }
                    y += rowH + 6f
                }
            }
        }
        return (y - cardTop) + innerPad - 4f
    }

    private fun measureExecutiveHeight(
        data: ReceiptDocumentData,
        fonts: Fonts,
        logoBitmap: Bitmap?,
        cardWidth: Float
    ): Float = drawExecutiveProfessional(null, data, fonts, logoBitmap, 0f, 0f, cardWidth)

    // =========================================================================
    // TEMPLATE 2: MODERN FINANCIAL (Fintech Hero Card)
    // =========================================================================
    private fun drawModernFinancial(
        canvas: Canvas?,
        data: ReceiptDocumentData,
        fonts: Fonts,
        logoBitmap: Bitmap?,
        cardLeft: Float,
        cardTop: Float,
        cardWidth: Float
    ): Float {
        val emeraldDark = Color.parseColor("#065F46")
        val emeraldBright = Color.parseColor("#059669")
        val borderTint = Color.parseColor("#D1FAE5")
        val mutedText = Color.parseColor("#64748B")
        val darkText = Color.parseColor("#0F172A")
        val tileBg = Color.parseColor("#F8FAFC")
        val tileBorder = Color.parseColor("#E2E8F0")
        val isRtl = data.formatting.isRtl
        val f = data.formatting

        val innerPad = 18f
        val contentLeft = cardLeft + innerPad
        val contentW = cardWidth - innerPad * 2f

        val totalHeightMeasureOnly = if (canvas != null) {
            drawModernFinancial(null, data, fonts, logoBitmap, 0f, 0f, cardWidth)
        } else 0f

        if (canvas != null) {
            val outerRect = RectF(cardLeft, cardTop, cardLeft + cardWidth, cardTop + totalHeightMeasureOnly)
            canvas.drawRoundRect(outerRect, 18f, 18f, fillPaint(Color.WHITE))
            canvas.drawRoundRect(outerRect, 18f, 18f, strokePaint(borderTint, 1.4f))
        }

        var y = cardTop + innerPad

        data.orderedSections.forEach { section ->
            when (section) {
                ReceiptSectionBlock.HEADER_BRANDING -> {
                    val logoSize = if (data.showLogo) 42f else 0f
                    val logoGap = if (data.showLogo) 10f else 0f
                    val pillW = 92f
                    val textW = (contentW - logoSize - logoGap - pillW - 12f).coerceAtLeast(130f)
                    val titleL = staticLayout(data.officeName, textPaint(darkText, 14f, fonts.bold), textW, isRtl)
                    val subText = listOfNotNull(
                        data.officePhone.takeIf { it.isNotBlank() },
                        data.vatNumber.takeIf { it.isNotBlank() }?.let { "${f.label("ضريبي", "VAT")}: $it" },
                        data.crNumber.takeIf { it.isNotBlank() }?.let { "${f.label("س.ت", "CR")}: $it" }
                    ).joinToString(" • ")
                    val subL = if (subText.isNotBlank()) staticLayout(subText, textPaint(mutedText, 9f, fonts.regular), textW, isRtl) else null
                    val h = maxOf(logoSize, titleL.height + (subL?.let { it.height + 3f } ?: 0f), 32f)

                    if (canvas != null) {
                        val pillX = if (isRtl) contentLeft else contentLeft + contentW - pillW
                        drawStatusPill(canvas, data.statusText, data.isPaid, data.isOverdue, fonts, pillX, y + 4f, pillW, isRtl)
                        val brandRight = if (isRtl) contentLeft + contentW else contentLeft + contentW - pillW - 10f
                        if (data.showLogo) {
                            val lLeft = if (isRtl) brandRight - logoSize else contentLeft
                            drawLogoOrMonogram(canvas, logoBitmap, data.officeName, fonts, lLeft, y, logoSize, Color.parseColor("#ECFDF5"), emeraldDark)
                        }
                        val tLeft = if (isRtl) brandRight - logoSize - logoGap - textW else contentLeft + logoSize + logoGap
                        drawStatic(canvas, titleL, tLeft, y)
                        subL?.let { drawStatic(canvas, it, tLeft, y + titleL.height + 3f) }
                    }
                    y += h + 12f
                }

                ReceiptSectionBlock.AMOUNT_HIGHLIGHT -> {
                    val titleL = staticLayout(data.receiptTitle, textPaint(Color.parseColor("#D1FAE5"), 10.5f, fonts.bold), contentW - 140f, isRtl)
                    val recL = staticLayout(data.receiptNumber, textPaint(Color.WHITE, 10f, fonts.bold), 124f, isRtl, Layout.Alignment.ALIGN_CENTER)
                    val amtL = staticLayout(data.amountFormatted, textPaint(Color.WHITE, 24f, fonts.bold), contentW - 28f, isRtl)
                    val wordsL = if (data.amountInWords.isNotBlank()) {
                        staticLayout(data.amountInWords, textPaint(Color.parseColor("#ECFDF5"), 9.8f, fonts.regular), contentW - 28f, isRtl)
                    } else null
                    val heroH = 14f + maxOf(titleL.height.toFloat(), recL.height + 8f) + 6f + amtL.height + (wordsL?.let { it.height + 6f } ?: 0f) + 14f

                    if (canvas != null) {
                        val heroRect = RectF(contentLeft, y, contentLeft + contentW, y + heroH)
                        val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = LinearGradient(
                                heroRect.left, heroRect.top, heroRect.right, heroRect.bottom,
                                emeraldDark, emeraldBright, Shader.TileMode.CLAMP
                            )
                        }
                        canvas.drawRoundRect(heroRect, 14f, 14f, gradPaint)
                        val pillW = 124f
                        val pillX = if (isRtl) contentLeft + 14f else contentLeft + contentW - 14f - pillW
                        val pillRect = RectF(pillX, y + 12f, pillX + pillW, y + 12f + recL.height + 8f)
                        canvas.drawRoundRect(pillRect, 16f, 16f, fillPaint(Color.argb(46, 255, 255, 255)))
                        drawStatic(canvas, recL, pillX, y + 16f)

                        val titleX = if (isRtl) contentLeft + 14f + pillW + 10f else contentLeft + 14f
                        drawStatic(canvas, titleL, titleX, y + 14f)

                        val ay = y + 14f + maxOf(titleL.height.toFloat(), recL.height + 8f) + 6f
                        drawStatic(canvas, amtL, contentLeft + 14f, ay)
                        wordsL?.let { drawStatic(canvas, it, contentLeft + 14f, ay + amtL.height + 4f) }
                    }
                    y += heroH + 10f
                }

                ReceiptSectionBlock.PARTIES_AND_PROPERTY -> if (data.hasPartiesData) {
                    val tiles = buildList {
                        if (data.tenantName.isNotBlank() || data.tenantPhone.isNotBlank() || data.contractNumber.isNotBlank()) {
                            val sec = listOfNotNull(
                                data.tenantPhone.takeIf { it.isNotBlank() },
                                data.contractNumber.takeIf { it.isNotBlank() }?.let { "${f.label("عقد", "Contract")}: $it" }
                            ).joinToString(" • ")
                            add(
                                Triple(
                                    f.label("المستأجر والعقد", "Tenant & Contract"),
                                    data.tenantName.ifBlank { data.contractNumber },
                                    if (data.tenantName.isNotBlank()) sec else data.tenantPhone
                                )
                            )
                        }
                        if (data.propertyAndUnit.isNotBlank() || data.propertyAddress.isNotBlank()) {
                            add(
                                Triple(
                                    f.label("الوحدة والعقار", "Property & Unit"),
                                    data.propertyAndUnit.ifBlank { data.propertyAddress },
                                    if (data.propertyAndUnit.isNotBlank()) data.propertyAddress else ""
                                )
                            )
                        }
                    }
                    y += drawModernTilesRow(canvas, tiles, contentLeft, y, contentW, isRtl, fonts, tileBg, tileBorder) + 10f
                }

                ReceiptSectionBlock.PAYMENT_BREAKDOWN -> {
                    val topTiles = listOf(
                        Triple(f.label("الفئة والوسيلة", "Category & Method"), data.categoryText, data.paymentMethodText),
                        Triple(
                            f.label("التاريخ", "Dates"),
                            data.paymentDateText.ifBlank { data.dueDateText },
                            if (data.paymentDateText.isNotBlank()) "${f.label("الاستحقاق:", "Due:")} ${data.dueDateText}" else ""
                        )
                    )
                    y += drawModernTilesRow(canvas, topTiles, contentLeft, y, contentW, isRtl, fonts, tileBg, tileBorder) + 8f
                    if (data.paymentLineItems.isNotEmpty()) {
                        y += drawBreakdownTableBox(
                            canvas = canvas,
                            data = data,
                            left = contentLeft,
                            top = y,
                            width = contentW,
                            isRtl = isRtl,
                            fonts = fonts,
                            accentColor = emeraldDark,
                            headerBg = Color.parseColor("#ECFDF5"),
                            borderColor = tileBorder
                        ) + 8f
                    }
                    val extraRows = buildList {
                        data.vatBreakdown?.let { vat ->
                            add(vat.subtotalLabel to vat.subtotalFormatted)
                            add(vat.vatRateLabel to vat.vatAmountFormatted)
                        }
                        if (data.issuedByName.isNotBlank()) add(f.label("أصدره", "Issued By") to data.issuedByName)
                    }
                    if (extraRows.isNotEmpty()) {
                        y += drawKeyValueBox(
                            canvas, extraRows, contentLeft, y, contentW, isRtl,
                            textPaint(mutedText, 9.5f, fonts.regular),
                            textPaint(darkText, 10f, fonts.bold),
                            tileBg, tileBorder
                        ) + 10f
                    }
                }

                ReceiptSectionBlock.INSTALLMENT_AND_BALANCE -> if (data.hasInstallmentOrBalanceData) {
                    val bannerText = buildString {
                        if (data.installmentLabel.isNotBlank()) append(data.installmentLabel)
                        if (data.remainingBalanceFormatted.isNotBlank()) {
                            if (isNotEmpty()) append("   •   ")
                            append("${f.label("الرصيد المتبقي:", "Remaining:")} ${data.remainingBalanceFormatted}")
                        }
                    }
                    val bl = staticLayout(bannerText, textPaint(emeraldDark, 10f, fonts.bold), contentW - 20f, isRtl)
                    val bh = bl.height + 16f
                    if (canvas != null) {
                        val rect = RectF(contentLeft, y, contentLeft + contentW, y + bh)
                        canvas.drawRoundRect(rect, 10f, 10f, fillPaint(Color.parseColor("#F0FDF4")))
                        canvas.drawRoundRect(rect, 10f, 10f, strokePaint(Color.parseColor("#BBF7D0"), 1f))
                        drawStatic(canvas, bl, contentLeft + 10f, y + 8f)
                    }
                    y += bh + 10f
                }

                ReceiptSectionBlock.NOTES_AND_FOOTER -> if (data.hasNotesOrFooterData) {
                    if (data.notesText.isNotBlank()) {
                        val nl = staticLayout("${f.label("ملاحظات:", "Notes:")} ${data.notesText}", textPaint(Color.parseColor("#475569"), 9.5f, fonts.regular), contentW, isRtl)
                        if (canvas != null) drawStatic(canvas, nl, contentLeft, y)
                        y += nl.height + 6f
                    }
                    if (data.footerNote.isNotBlank()) {
                        val fl = staticLayout(data.footerNote, textPaint(mutedText, 8.8f, fonts.regular), contentW, isRtl)
                        if (canvas != null) drawStatic(canvas, fl, contentLeft, y)
                        y += fl.height + 8f
                    }
                }

                ReceiptSectionBlock.QR_AND_SIGNATURES -> if (data.showQrCode || data.showSignature) {
                    val qrSize = if (data.showQrCode) 64f else 0f
                    val textW = (contentW - 24f - (if (data.showQrCode) qrSize + 12f else 0f)).coerceAtLeast(120f)
                    val hL = staticLayout(data.verificationHint, textPaint(darkText, 9.5f, fonts.bold), textW, isRtl)
                    val sL = if (data.showSignature) {
                        staticLayout("${f.label("التوقيع المعتمد:", "Authorized:")} ${data.issuedByName.ifBlank { data.officeName }}", textPaint(mutedText, 9f, fonts.regular), textW, isRtl)
                    } else null
                    val bannerH = maxOf(qrSize + 16f, hL.height + (sL?.height ?: 0) + 22f)
                    if (canvas != null) {
                        val rect = RectF(contentLeft, y, contentLeft + contentW, y + bannerH)
                        canvas.drawRoundRect(rect, 12f, 12f, fillPaint(tileBg))
                        canvas.drawRoundRect(rect, 12f, 12f, strokePaint(tileBorder, 1f))
                        if (data.showQrCode) {
                            val qx = if (isRtl) contentLeft + contentW - 10f - qrSize else contentLeft + 10f
                            drawQrBox(canvas, data, qx, y + 8f, qrSize, emeraldDark)
                        }
                        val tx = if (isRtl) contentLeft + 12f else contentLeft + 10f + (if (data.showQrCode) qrSize + 12f else 0f)
                        drawStatic(canvas, hL, tx, y + 12f)
                        sL?.let { drawStatic(canvas, it, tx, y + 16f + hL.height) }
                    }
                    y += bannerH + 8f
                }
            }
        }
        return (y - cardTop) + innerPad - 4f
    }

    // =========================================================================
    // TEMPLATE 3: MOBILE VERTICAL (Centered Mobile / WhatsApp Ticket)
    // =========================================================================
    private fun drawMobileVertical(
        canvas: Canvas?,
        data: ReceiptDocumentData,
        fonts: Fonts,
        logoBitmap: Bitmap?,
        cardLeft: Float,
        cardTop: Float,
        cardWidth: Float
    ): Float {
        val tealAccent = Color.parseColor("#0F766E")
        val darkText = Color.parseColor("#0F172A")
        val mutedText = Color.parseColor("#64748B")
        val borderSlate = Color.parseColor("#CBD5E1")
        val isRtl = data.formatting.isRtl
        val f = data.formatting

        val innerPad = 20f
        val contentLeft = cardLeft + innerPad
        val contentW = cardWidth - innerPad * 2f

        val totalHeightMeasureOnly = if (canvas != null) {
            drawMobileVertical(null, data, fonts, logoBitmap, 0f, 0f, cardWidth)
        } else 0f

        if (canvas != null) {
            val outerRect = RectF(cardLeft, cardTop, cardLeft + cardWidth, cardTop + totalHeightMeasureOnly)
            canvas.drawRoundRect(outerRect, 22f, 22f, fillPaint(Color.WHITE))
            canvas.drawRoundRect(outerRect, 22f, 22f, strokePaint(borderSlate, 1.2f))
        }

        var y = cardTop + innerPad

        data.orderedSections.forEach { section ->
            when (section) {
                ReceiptSectionBlock.HEADER_BRANDING -> {
                    val logoSize = if (data.showLogo) 48f else 0f
                    if (data.showLogo) {
                        if (canvas != null) {
                            drawLogoOrMonogram(
                                canvas, logoBitmap, data.officeName, fonts,
                                cardLeft + (cardWidth - logoSize) / 2f, y, logoSize,
                                Color.argb(30, 15, 118, 110), tealAccent
                            )
                        }
                        y += logoSize + 8f
                    }
                    val officeL = staticLayout(data.officeName, textPaint(darkText, 14.5f, fonts.bold), contentW, isRtl, Layout.Alignment.ALIGN_CENTER)
                    val subL = staticLayout("${data.receiptTitle} • ${data.receiptNumber}", textPaint(tealAccent, 10f, fonts.bold), contentW, isRtl, Layout.Alignment.ALIGN_CENTER)
                    if (canvas != null) {
                        drawStatic(canvas, officeL, contentLeft, y)
                        drawStatic(canvas, subL, contentLeft, y + officeL.height + 3f)
                    }
                    y += officeL.height + subL.height + 14f
                }

                ReceiptSectionBlock.AMOUNT_HIGHLIGHT -> {
                    val pillW = 96f
                    val amtL = staticLayout(data.amountFormatted, textPaint(darkText, 24f, fonts.bold), contentW, isRtl, Layout.Alignment.ALIGN_CENTER)
                    val wordsL = if (data.amountInWords.isNotBlank()) {
                        staticLayout(data.amountInWords, textPaint(Color.parseColor("#475569"), 9.5f, fonts.regular), contentW, isRtl, Layout.Alignment.ALIGN_CENTER)
                    } else null
                    if (canvas != null) {
                        drawStatusPill(canvas, data.statusText, data.isPaid, data.isOverdue, fonts, cardLeft + (cardWidth - pillW) / 2f, y, pillW, isRtl)
                        drawStatic(canvas, amtL, contentLeft, y + 30f)
                        wordsL?.let { drawStatic(canvas, it, contentLeft, y + 34f + amtL.height) }
                    }
                    val divY = y + 34f + amtL.height + (wordsL?.let { it.height + 10f } ?: 4f) + 6f
                    if (canvas != null) {
                        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = borderSlate
                            strokeWidth = 1.6f
                            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
                        }
                        canvas.drawLine(cardLeft + 10f, divY, cardLeft + cardWidth - 10f, divY, dashPaint)
                        canvas.drawCircle(cardLeft, divY, 7f, fillPaint(Color.parseColor("#E2E8F0")))
                        canvas.drawCircle(cardLeft + cardWidth, divY, 7f, fillPaint(Color.parseColor("#E2E8F0")))
                    }
                    y = divY + 14f
                }

                ReceiptSectionBlock.PARTIES_AND_PROPERTY -> if (data.hasPartiesData) {
                    val rows = buildList {
                        if (data.tenantName.isNotBlank()) add(f.label("المستأجر", "Tenant") to data.tenantName)
                        if (data.tenantPhone.isNotBlank()) add(f.label("الجوال", "Phone") to data.tenantPhone)
                        if (data.contractNumber.isNotBlank()) add(f.label("رقم العقد", "Contract") to data.contractNumber)
                        val propText = listOfNotNull(
                            data.propertyName.takeIf { it.isNotBlank() },
                            data.propertyAddress.takeIf { it.isNotBlank() }
                        ).joinToString(" — ")
                        if (propText.isNotBlank()) add(f.label("العقار", "Property") to propText)
                        if (data.unitNumbersText.isNotBlank()) add(f.label("الوحدة", "Unit(s)") to data.unitNumbersText)
                    }
                    y += drawTicketRows(canvas, rows, contentLeft, y, contentW, isRtl, fonts, mutedText, darkText) + 8f
                }

                ReceiptSectionBlock.PAYMENT_BREAKDOWN -> {
                    val rows = buildList {
                        add(f.label("البيان", "Item") to data.categoryText)
                        if (data.paymentMethodText.isNotBlank()) add(f.label("الدفع", "Method") to data.paymentMethodText)
                        add(f.label("التاريخ", "Date") to data.paymentDateText.ifBlank { data.dueDateText })
                    }
                    y += drawTicketRows(canvas, rows, contentLeft, y, contentW, isRtl, fonts, mutedText, darkText) + 6f
                    if (data.paymentLineItems.isNotEmpty()) {
                        y += drawBreakdownTableBox(
                            canvas = canvas,
                            data = data,
                            left = contentLeft,
                            top = y,
                            width = contentW,
                            isRtl = isRtl,
                            fonts = fonts,
                            accentColor = tealAccent,
                            headerBg = Color.parseColor("#F0FDFA"),
                            borderColor = Color.parseColor("#E2E8F0"),
                            compact = true
                        ) + 6f
                    }
                    val postRows = buildList {
                        data.vatBreakdown?.let { vat ->
                            add(vat.subtotalLabel to vat.subtotalFormatted)
                            add(vat.vatRateLabel to vat.vatAmountFormatted)
                        }
                        if (data.issuedByName.isNotBlank()) add(f.label("المُصدر", "Issued By") to data.issuedByName)
                    }
                    if (postRows.isNotEmpty()) {
                        y += drawTicketRows(canvas, postRows, contentLeft, y, contentW, isRtl, fonts, mutedText, darkText) + 8f
                    }
                }

                ReceiptSectionBlock.INSTALLMENT_AND_BALANCE -> if (data.hasInstallmentOrBalanceData) {
                    val rows = buildList {
                        if (data.installmentLabel.isNotBlank()) add(f.label("الدفعة", "Payment") to data.installmentLabel)
                        if (data.remainingBalanceFormatted.isNotBlank()) add(f.label("المتبقي", "Remaining") to data.remainingBalanceFormatted)
                    }
                    y += drawTicketRows(canvas, rows, contentLeft, y, contentW, isRtl, fonts, mutedText, tealAccent) + 8f
                }

                ReceiptSectionBlock.NOTES_AND_FOOTER -> if (data.hasNotesOrFooterData) {
                    if (data.notesText.isNotBlank()) {
                        val nl = staticLayout(data.notesText, textPaint(Color.parseColor("#475569"), 9.5f, fonts.regular), contentW, isRtl, Layout.Alignment.ALIGN_CENTER)
                        if (canvas != null) drawStatic(canvas, nl, contentLeft, y)
                        y += nl.height + 6f
                    }
                    if (data.footerNote.isNotBlank()) {
                        val fl = staticLayout(data.footerNote, textPaint(mutedText, 8.8f, fonts.regular), contentW, isRtl, Layout.Alignment.ALIGN_CENTER)
                        if (canvas != null) drawStatic(canvas, fl, contentLeft, y)
                        y += fl.height + 8f
                    }
                }

                ReceiptSectionBlock.QR_AND_SIGNATURES -> if (data.showQrCode) {
                    val qrSize = 78f
                    val vL = staticLayout(data.verificationHint, textPaint(mutedText, 8.5f, fonts.regular), contentW, isRtl, Layout.Alignment.ALIGN_CENTER)
                    if (canvas != null) {
                        val qx = cardLeft + (cardWidth - qrSize) / 2f
                        drawQrBox(canvas, data, qx, y, qrSize, tealAccent)
                        drawStatic(canvas, vL, contentLeft, y + qrSize + 5f)
                    }
                    y += qrSize + vL.height + 12f
                }
            }
        }
        return (y - cardTop) + innerPad - 4f
    }

    // =========================================================================
    // SHARED DRAWING PRIMITIVES
    // =========================================================================
    private fun drawKeyValueBox(
        canvas: Canvas?,
        rows: List<Pair<String, String>>,
        left: Float,
        top: Float,
        width: Float,
        isRtl: Boolean,
        labelPaint: TextPaint,
        valPaint: TextPaint,
        bgColor: Int,
        borderColor: Int
    ): Float {
        if (rows.isEmpty()) return 0f
        val pad = 10f
        val labelW = (width - pad * 2f) * 0.42f
        val valW = (width - pad * 2f) * 0.54f
        val measured = rows.map { (k, v) ->
            val kl = staticLayout(k, labelPaint, labelW, isRtl)
            val vl = staticLayout(v, valPaint, valW, isRtl, Layout.Alignment.ALIGN_OPPOSITE)
            Triple(kl, vl, maxOf(kl.height, vl.height) + 8f)
        }
        val boxH = pad * 2f + measured.sumOf { it.third.toDouble() }.toFloat() - 4f
        if (canvas != null) {
            val rect = RectF(left, top, left + width, top + boxH)
            canvas.drawRoundRect(rect, 8f, 8f, fillPaint(bgColor))
            canvas.drawRoundRect(rect, 8f, 8f, strokePaint(borderColor, 1f))
            var cy = top + pad
            measured.forEachIndexed { idx, (kl, vl, rowH) ->
                if (isRtl) {
                    drawStatic(canvas, kl, left + width - pad - labelW, cy)
                    drawStatic(canvas, vl, left + pad, cy)
                } else {
                    drawStatic(canvas, kl, left + pad, cy)
                    drawStatic(canvas, vl, left + width - pad - valW, cy)
                }
                cy += rowH
                if (idx < measured.lastIndex) {
                    canvas.drawLine(left + pad, cy - 4f, left + width - pad, cy - 4f, strokePaint(Color.parseColor("#F1F5F9"), 0.8f))
                }
            }
        }
        return boxH
    }

    private fun drawBreakdownTableBox(
        canvas: Canvas?,
        data: ReceiptDocumentData,
        left: Float,
        top: Float,
        width: Float,
        isRtl: Boolean,
        fonts: Fonts,
        accentColor: Int,
        headerBg: Int,
        borderColor: Int,
        compact: Boolean = false
    ): Float {
        if (data.paymentLineItems.isEmpty()) return 0f
        val f = data.formatting
        val hasRem = data.hasTableRemainingColumn
        val pad = 8f
        val innerW = width - pad * 2f
        val fs = if (compact) 8.3f else 8.8f
        val hdrPaint = textPaint(accentColor, fs, fonts.bold)
        val unitPaint = textPaint(Color.parseColor("#334155"), fs, fonts.regular)
        val descPaint = textPaint(Color.parseColor("#0F172A"), fs, fonts.regular)
        val commDescPaint = textPaint(Color.parseColor("#92400E"), fs, fonts.bold)
        val duePaint = textPaint(Color.parseColor("#334155"), fs, fonts.regular)
        val paidPaint = textPaint(Color.parseColor("#0F172A"), fs, fonts.bold)
        val remPaint = textPaint(Color.parseColor("#B45309"), fs, fonts.bold)
        val mutedPaint = textPaint(Color.parseColor("#94A3B8"), fs, fonts.regular)

        val colFractions = if (hasRem) {
            listOf(0.15f, 0.33f, 0.17f, 0.18f, 0.17f)
        } else {
            listOf(0.16f, 0.44f, 0.20f, 0.20f)
        }
        val colWidths = colFractions.map { innerW * it }

        fun colStartX(colIdx: Int): Float {
            return if (isRtl) {
                var offset = 0f
                for (i in 0 until colIdx) offset += colWidths[i]
                left + width - pad - offset - colWidths[colIdx]
            } else {
                var offset = 0f
                for (i in 0 until colIdx) offset += colWidths[i]
                left + pad + offset
            }
        }

        val hdrLabels = buildList {
            add(f.label("الوحدة", "Unit") to Layout.Alignment.ALIGN_NORMAL)
            add(f.label("البيان", "Item") to Layout.Alignment.ALIGN_NORMAL)
            add(f.label("المستحق", "Due") to Layout.Alignment.ALIGN_OPPOSITE)
            add(f.label("المدفوع", "Paid") to Layout.Alignment.ALIGN_OPPOSITE)
            if (hasRem) add(f.label("المتبقي", "Rem.") to Layout.Alignment.ALIGN_OPPOSITE)
        }
        val hdrLayouts = hdrLabels.mapIndexed { idx, (label, align) ->
            staticLayout(label, if (hasRem && idx == 4) remPaint else hdrPaint, colWidths[idx] - 4f, isRtl, align)
        }
        val hdrH = hdrLayouts.maxOf { it.height } + 10f

        data class MeasuredTableRow(
            val layouts: List<StaticLayout>,
            val height: Float,
            val isComm: Boolean
        )
        val measuredRows = data.paymentLineItems.map { item ->
            val l0 = staticLayout(item.unitNumber, unitPaint, colWidths[0] - 4f, isRtl)
            val l1 = staticLayout(item.description, if (item.isCommissionOrFee) commDescPaint else descPaint, colWidths[1] - 4f, isRtl)
            val l2 = staticLayout(item.dueFormatted, duePaint, colWidths[2] - 4f, isRtl, Layout.Alignment.ALIGN_OPPOSITE)
            val l3 = staticLayout(item.paidFormatted, paidPaint, colWidths[3] - 4f, isRtl, Layout.Alignment.ALIGN_OPPOSITE)
            val rowLayouts = buildList {
                add(l0); add(l1); add(l2); add(l3)
                if (hasRem) {
                    val rp = if (item.remainingAmount >= 0.01) remPaint else mutedPaint
                    add(staticLayout(item.remainingFormatted, rp, colWidths[4] - 4f, isRtl, Layout.Alignment.ALIGN_OPPOSITE))
                }
            }
            val rowH = rowLayouts.maxOf { it.height } + 8f
            MeasuredTableRow(rowLayouts, rowH, item.isCommissionOrFee)
        }

        val summaryRows = buildList {
            if (data.hasSeparateCommissionsOrFees) {
                add(Triple(f.label("إجمالي الإيجار", "Rent Subtotal"), data.rentSubtotalFormatted, Color.parseColor("#0F172A")))
                add(Triple(f.label("العمولات والرسوم (منفصلة)", "Commissions & Fees (Separate)"), data.commissionsAndFeesTotalFormatted, Color.parseColor("#92400E")))
            } else if (data.isCommissionOrFeeReceipt) {
                add(Triple(f.label("تصنيف البند", "Classification"), f.label("عمولات ورسوم (منفصل عن الإيجار)", "Commissions & Fees"), Color.parseColor("#92400E")))
            }
            if (data.totalDueFormatted.isNotBlank()) {
                add(Triple(f.label("الإجمالي المستحق", "Total Due"), data.totalDueFormatted, Color.parseColor("#334155")))
            }
        }
        val measuredSummaries = summaryRows.map { (lbl, value, col) ->
            val sl = staticLayout(lbl, textPaint(Color.parseColor("#64748B"), fs, fonts.regular), innerW * 0.54f, isRtl)
            val sv = staticLayout(value, textPaint(col, fs + 0.4f, fonts.bold), innerW * 0.44f, isRtl, Layout.Alignment.ALIGN_OPPOSITE)
            Triple(sl, sv, maxOf(sl.height, sv.height) + 6f)
        }

        val totalH = pad * 2f + hdrH + measuredRows.sumOf { it.height.toDouble() }.toFloat() +
            (if (measuredSummaries.isNotEmpty()) 6f + measuredSummaries.sumOf { it.third.toDouble() }.toFloat() else 0f)

        if (canvas != null) {
            val outer = RectF(left, top, left + width, top + totalH)
            canvas.drawRoundRect(outer, 8f, 8f, fillPaint(Color.WHITE))
            canvas.drawRoundRect(outer, 8f, 8f, strokePaint(borderColor, 1f))

            var cy = top + pad
            val hdrRect = RectF(left + pad, cy, left + width - pad, cy + hdrH)
            canvas.drawRoundRect(hdrRect, 5f, 5f, fillPaint(headerBg))
            hdrLayouts.forEachIndexed { idx, layout ->
                drawStatic(canvas, layout, colStartX(idx) + 2f, cy + 5f)
            }
            cy += hdrH + 2f

            measuredRows.forEachIndexed { rIdx, mRow ->
                if (mRow.isComm) {
                    val commRect = RectF(left + pad, cy, left + width - pad, cy + mRow.height - 2f)
                    canvas.drawRoundRect(commRect, 4f, 4f, fillPaint(Color.parseColor("#FFFBEB")))
                }
                mRow.layouts.forEachIndexed { colIdx, layout ->
                    drawStatic(canvas, layout, colStartX(colIdx) + 2f, cy + 3f)
                }
                cy += mRow.height
                if (rIdx < measuredRows.lastIndex) {
                    canvas.drawLine(left + pad, cy - 2f, left + width - pad, cy - 2f, strokePaint(Color.parseColor("#F1F5F9"), 0.8f))
                }
            }

            if (measuredSummaries.isNotEmpty()) {
                canvas.drawLine(left + pad, cy + 2f, left + width - pad, cy + 2f, strokePaint(borderColor, 0.9f))
                cy += 6f
                measuredSummaries.forEach { (sl, sv, sh) ->
                    if (isRtl) {
                        drawStatic(canvas, sl, left + width - pad - innerW * 0.54f, cy)
                        drawStatic(canvas, sv, left + pad, cy)
                    } else {
                        drawStatic(canvas, sl, left + pad, cy)
                        drawStatic(canvas, sv, left + width - pad - innerW * 0.44f, cy)
                    }
                    cy += sh
                }
            }
        }
        return totalH
    }

    private fun drawTicketRows(
        canvas: Canvas?,
        rows: List<Pair<String, String>>,
        left: Float,
        top: Float,
        width: Float,
        isRtl: Boolean,
        fonts: Fonts,
        labelColor: Int,
        valueColor: Int
    ): Float {
        if (rows.isEmpty()) return 0f
        val labelPaint = textPaint(labelColor, 9.5f, fonts.regular)
        val valPaint = textPaint(valueColor, 10f, fonts.bold)
        val labelW = width * 0.42f
        val valW = width * 0.55f
        var y = top
        rows.forEach { (k, v) ->
            val kl = staticLayout(k, labelPaint, labelW, isRtl)
            val vl = staticLayout(v, valPaint, valW, isRtl, Layout.Alignment.ALIGN_OPPOSITE)
            val rowH = maxOf(kl.height, vl.height) + 6f
            if (canvas != null) {
                if (isRtl) {
                    drawStatic(canvas, kl, left + width - labelW, y)
                    drawStatic(canvas, vl, left, y)
                } else {
                    drawStatic(canvas, kl, left, y)
                    drawStatic(canvas, vl, left + width - valW, y)
                }
            }
            y += rowH
        }
        return y - top
    }

    private fun drawModernTilesRow(
        canvas: Canvas?,
        tiles: List<Triple<String, String, String>>,
        left: Float,
        top: Float,
        width: Float,
        isRtl: Boolean,
        fonts: Fonts,
        bg: Int,
        border: Int
    ): Float {
        if (tiles.isEmpty()) return 0f
        val gap = 8f
        val tileW = if (tiles.size == 1) width else (width - gap) / 2f
        val titleP = textPaint(Color.parseColor("#64748B"), 8.8f, fonts.regular)
        val primP = textPaint(Color.parseColor("#0F172A"), 10.5f, fonts.bold)
        val secP = textPaint(Color.parseColor("#475569"), 9.2f, fonts.regular)
        val measured = tiles.map { (t, p, s) ->
            val tl = staticLayout(t, titleP, tileW - 18f, isRtl)
            val pl = if (p.isNotBlank()) staticLayout(p, primP, tileW - 18f, isRtl) else null
            val sl = if (s.isNotBlank()) staticLayout(s, secP, tileW - 18f, isRtl) else null
            val h = 16f + tl.height + (pl?.let { it.height + 3f } ?: 0f) + (sl?.let { it.height + 2f } ?: 0f)
            Triple(tl, pl, sl) to h
        }
        val maxH = measured.maxOf { it.second }
        if (canvas != null) {
            measured.forEachIndexed { idx, (layouts, _) ->
                val x = if (isRtl && tiles.size == 2) left + (1 - idx) * (tileW + gap) else left + idx * (tileW + gap)
                val rect = RectF(x, top, x + tileW, top + maxH)
                canvas.drawRoundRect(rect, 10f, 10f, fillPaint(bg))
                canvas.drawRoundRect(rect, 10f, 10f, strokePaint(border, 1f))
                var cy = top + 8f
                drawStatic(canvas, layouts.first, x + 9f, cy)
                cy += layouts.first.height + 3f
                layouts.second?.let {
                    drawStatic(canvas, it, x + 9f, cy)
                    cy += it.height + 2f
                }
                layouts.third?.let { drawStatic(canvas, it, x + 9f, cy) }
            }
        }
        return maxH
    }

    private fun drawStatusPill(
        canvas: Canvas,
        text: String,
        isPaid: Boolean,
        isOverdue: Boolean,
        fonts: Fonts,
        left: Float,
        top: Float,
        width: Float,
        isRtl: Boolean
    ) {
        val bg = when {
            isPaid -> Color.parseColor("#DCFCE7")
            isOverdue -> Color.parseColor("#FEE2E2")
            else -> Color.parseColor("#FEF3C7")
        }
        val fg = when {
            isPaid -> Color.parseColor("#166534")
            isOverdue -> Color.parseColor("#991B1B")
            else -> Color.parseColor("#92400E")
        }
        val l = staticLayout(text, textPaint(fg, 9.5f, fonts.bold), width - 10f, isRtl, Layout.Alignment.ALIGN_CENTER)
        val rect = RectF(left, top, left + width, top + l.height + 9f)
        canvas.drawRoundRect(rect, 999f, 999f, fillPaint(bg))
        drawStatic(canvas, l, left + 5f, top + 4.5f)
    }

    private fun drawLogoOrMonogram(
        canvas: Canvas,
        logoBitmap: Bitmap?,
        officeName: String,
        fonts: Fonts,
        left: Float,
        top: Float,
        size: Float,
        bgColor: Int,
        fgColor: Int
    ) {
        val rect = RectF(left, top, left + size, top + size)
        if (logoBitmap != null) {
            canvas.drawRoundRect(rect, 9f, 9f, fillPaint(Color.WHITE))
            canvas.drawBitmap(logoBitmap, null, rect, null)
            canvas.drawRoundRect(rect, 9f, 9f, strokePaint(Color.parseColor("#CBD5E1"), 0.8f))
        } else {
            canvas.drawRoundRect(rect, 9f, 9f, fillPaint(bgColor))
            val mono = officeName.trim().take(2).uppercase().ifBlank { "AP" }
            val lp = textPaint(fgColor, size * 0.34f, fonts.bold)
            val l = staticLayout(mono, lp, size, false, Layout.Alignment.ALIGN_CENTER)
            drawStatic(canvas, l, left, top + (size - l.height) / 2f)
        }
    }

    private fun drawSignatureBlock(
        canvas: Canvas,
        title: String,
        subtitle: String,
        leftX: Float,
        topY: Float,
        width: Float,
        fonts: Fonts,
        isRtl: Boolean
    ) {
        val tL = staticLayout(title, textPaint(Color.parseColor("#64748B"), 8.5f, fonts.regular), width, isRtl, Layout.Alignment.ALIGN_CENTER)
        val sL = staticLayout(subtitle, textPaint(Color.parseColor("#334155"), 8.8f, fonts.bold), width, isRtl, Layout.Alignment.ALIGN_CENTER)
        drawStatic(canvas, tL, leftX, topY)
        val lineY = topY + tL.height + 20f
        canvas.drawLine(leftX + 6f, lineY, leftX + width - 6f, lineY, strokePaint(Color.parseColor("#94A3B8"), 1f))
        drawStatic(canvas, sL, leftX, lineY + 4f)
    }

    private fun drawQrBox(
        canvas: Canvas,
        data: ReceiptDocumentData,
        left: Float,
        top: Float,
        size: Float,
        darkColor: Int
    ) {
        val outer = RectF(left, top, left + size, top + size)
        canvas.drawRoundRect(outer, 7f, 7f, fillPaint(Color.WHITE))
        canvas.drawRoundRect(outer, 7f, 7f, strokePaint(Color.parseColor("#CBD5E1"), 1f))
        data.qrMatrix.drawOnCanvas(
            canvas = canvas,
            bounds = RectF(left + 5f, top + 5f, left + size - 5f, top + size - 5f),
            darkColor = darkColor,
            lightColor = Color.WHITE
        )
    }

    private fun loadSafeBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val bytes = com.example.storage.LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(File(path))
            ?: return null
        if (bytes.isEmpty()) return null
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
    }

    private fun textPaint(color: Int, size: Float, typeface: Typeface): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = size
            this.typeface = typeface
            this.textAlign = Paint.Align.LEFT
        }

    private fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.style = Paint.Style.FILL
    }

    private fun strokePaint(color: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.style = Paint.Style.STROKE
        this.strokeWidth = width
    }

    private fun staticLayout(
        text: String,
        paint: TextPaint,
        maxWidth: Float,
        isRtl: Boolean,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeW = maxWidth.toInt().coerceAtLeast(16)
        val safeText = text.ifEmpty { " " }
        return StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, safeW)
            .setAlignment(alignment)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .setLineSpacing(1.5f, 1.04f)
            .build()
    }

    private fun drawStatic(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
