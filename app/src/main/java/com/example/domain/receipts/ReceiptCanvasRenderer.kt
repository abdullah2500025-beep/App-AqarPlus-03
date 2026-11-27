package com.example.domain.receipts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
import java.io.File
import java.io.FileOutputStream

object ReceiptCanvasRenderer {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f

    fun renderToPdfFile(
        context: Context,
        settings: CompanySettings,
        data: ReceiptDocumentData,
        outputFile: File
    ): File {
        val pdfDocument = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            drawReceiptOnCanvas(
                context = context,
                settings = settings,
                data = data,
                canvas = page.canvas,
                width = PAGE_WIDTH.toFloat(),
                height = PAGE_HEIGHT.toFloat()
            )
            pdfDocument.finishPage(page)
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { pdfDocument.writeTo(it) }
            return outputFile
        } finally {
            pdfDocument.close()
        }
    }

    fun renderToImageFile(
        context: Context,
        settings: CompanySettings,
        data: ReceiptDocumentData,
        outputFile: File,
        asJpeg: Boolean = false
    ): File {
        val imgWidth = data.exportQuality.imageWidthPx.coerceIn(900, 2400)
        val imgHeight = ((imgWidth.toFloat() / PAGE_WIDTH.toFloat()) * PAGE_HEIGHT.toFloat()).toInt()
        val bitmap = Bitmap.createBitmap(imgWidth, imgHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val scale = imgWidth.toFloat() / PAGE_WIDTH.toFloat()
            canvas.save()
            canvas.scale(scale, scale)
            drawReceiptOnCanvas(
                context = context,
                settings = settings,
                data = data,
                canvas = canvas,
                width = PAGE_WIDTH.toFloat(),
                height = PAGE_HEIGHT.toFloat()
            )
            canvas.restore()
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { out ->
                val fmt = if (asJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
                val q = if (asJpeg) 92 else 100
                bitmap.compress(fmt, q, out)
            }
            return outputFile
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawReceiptOnCanvas(
        context: Context,
        settings: CompanySettings,
        data: ReceiptDocumentData,
        canvas: Canvas,
        width: Float,
        height: Float
    ) {
        val isRtl = data.documentLanguage != DocumentLanguage.ENGLISH
        val typefaceRegular = loadTypeface(context, settings, bold = false)
        val typefaceBold = loadTypeface(context, settings, bold = true)

        val primaryColor = when (data.template) {
            ReceiptTemplateType.CLASSIC_EMERALD -> Color.parseColor("#0F5D3F")
            ReceiptTemplateType.MODERN_MINIMAL -> Color.parseColor("#111827")
            ReceiptTemplateType.EXECUTIVE_BORDERED -> Color.parseColor("#0B3B2E")
        }
        val accentLightColor = when (data.template) {
            ReceiptTemplateType.CLASSIC_EMERALD -> Color.parseColor("#ECFDF5")
            ReceiptTemplateType.MODERN_MINIMAL -> Color.parseColor("#F8FAFC")
            ReceiptTemplateType.EXECUTIVE_BORDERED -> Color.parseColor("#F0FDF4")
        }

        canvas.drawColor(Color.WHITE)

        val outerBorderPaint = Paint().apply {
            color = if (data.template == ReceiptTemplateType.EXECUTIVE_BORDERED) primaryColor else Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = if (data.template == ReceiptTemplateType.EXECUTIVE_BORDERED) 2.5f else 1f
        }
        canvas.drawRoundRect(
            RectF(MARGIN - 8f, MARGIN - 8f, width - MARGIN + 8f, height - MARGIN + 8f),
            12f,
            12f,
            outerBorderPaint
        )

        val headerBgPaint = Paint().apply { color = primaryColor }
        val cardBgPaint = Paint().apply { color = accentLightColor }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (data.template == ReceiptTemplateType.MODERN_MINIMAL) primaryColor else Color.WHITE
            textSize = 18f
            typeface = typefaceBold
        }
        val subHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (data.template == ReceiptTemplateType.MODERN_MINIMAL) Color.parseColor("#475569") else Color.parseColor("#D1FAE5")
            textSize = 10f
            typeface = typefaceRegular
        }
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 12f
            typeface = typefaceBold
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = typefaceRegular
        }
        val boldBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 12f
            typeface = typefaceBold
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
            typeface = typefaceRegular
        }
        val amountHeroPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 21f
            typeface = typefaceBold
        }

        val contentW = width - MARGIN * 2f
        var y = MARGIN + 6f

        for (block in data.sectionOrder) {
            if (y > height - MARGIN - 40f) break
            when (block) {
                ReceiptSectionBlock.HEADER_BRANDING -> {
                    val headerH = 82f
                    if (data.template != ReceiptTemplateType.MODERN_MINIMAL) {
                        canvas.drawRoundRect(RectF(MARGIN, y, width - MARGIN, y + headerH), 10f, 10f, headerBgPaint)
                    } else {
                        canvas.drawLine(MARGIN, y + headerH, width - MARGIN, y + headerH, dividerPaint)
                    }

                    if (data.showLogo && data.logoPath.isNotBlank()) {
                        runCatching {
                            val bmp = BitmapFactory.decodeFile(data.logoPath)
                            if (bmp != null) {
                                val logoSize = 52f
                                val logoLeft = if (isRtl) MARGIN + 12f else width - MARGIN - 12f - logoSize
                                val logoTop = y + (headerH - logoSize) / 2f
                                canvas.drawBitmap(bmp, null, RectF(logoLeft, logoTop, logoLeft + logoSize, logoTop + logoSize), null)
                                bmp.recycle()
                            }
                        }
                    }

                    val titleText = data.officeName
                    val voucherHeading = when (data.documentLanguage) {
                        DocumentLanguage.BILINGUAL -> "سند قبض مالي / Payment Receipt"
                        DocumentLanguage.ENGLISH -> "Payment Receipt Voucher"
                        DocumentLanguage.ARABIC -> "سند قبض مالي"
                    }
                    val taxLine = if (data.showTaxInfo) {
                        listOfNotNull(
                            data.crNumber.takeIf { it.isNotBlank() }?.let { "CR: $it" },
                            data.vatNumber.takeIf { it.isNotBlank() }?.let { "VAT: $it" }
                        ).joinToString(" • ")
                    } else ""

                    drawTextBlock(canvas, titleText, titlePaint, MARGIN + 14f, y + 12f, contentW - 84f, isRtl)
                    drawTextBlock(canvas, voucherHeading, subHeaderPaint, MARGIN + 14f, y + 38f, contentW - 84f, isRtl)
                    if (taxLine.isNotBlank()) {
                        drawTextBlock(canvas, taxLine, subHeaderPaint, MARGIN + 14f, y + 56f, contentW - 84f, isRtl)
                    }
                    y += headerH + 14f
                }

                ReceiptSectionBlock.AMOUNT_HIGHLIGHT -> {
                    val boxH = if (data.showAmountInWords) 86f else 66f
                    canvas.drawRoundRect(RectF(MARGIN, y, width - MARGIN, y + boxH), 10f, 10f, cardBgPaint)
                    drawTextBlock(
                        canvas,
                        "#${data.receiptNumber}  •  ${data.statusLabel}",
                        sectionTitlePaint,
                        MARGIN + 12f,
                        y + 10f,
                        contentW - 24f,
                        isRtl
                    )
                    drawTextBlock(
                        canvas,
                        data.formattedAmount,
                        amountHeroPaint,
                        MARGIN + 12f,
                        y + 30f,
                        contentW - 24f,
                        isRtl
                    )
                    if (data.showAmountInWords) {
                        drawTextBlock(
                            canvas,
                            data.amountInWords,
                            mutedPaint,
                            MARGIN + 12f,
                            y + 62f,
                            contentW - 24f,
                            isRtl
                        )
                    }
                    y += boxH + 12f
                }

                ReceiptSectionBlock.PARTIES_AND_PROPERTY -> {
                    val rows = mutableListOf<String>()
                    rows.add(labelValue("المستأجر", "Tenant", data.tenantName, data.documentLanguage))
                    if (data.showTenantPhone) {
                        rows.add(labelValue("الجوال", "Phone", data.tenantPhone, data.documentLanguage))
                    }
                    if (data.showUnitDetails) {
                        rows.add(labelValue("العقار / الوحدة", "Property / Unit", "${data.propertyName} • ${data.unitLabel}", data.documentLanguage))
                    }
                    rows.add(labelValue("تاريخ الدفع", "Paid Date", data.paidDateFormatted, data.documentLanguage))
                    y = drawKeyValueSection(canvas, rows, bodyPaint, dividerPaint, MARGIN, y, contentW, isRtl) + 8f
                }

                ReceiptSectionBlock.PAYMENT_BREAKDOWN -> {
                    val rows = mutableListOf<String>()
                    rows.add(labelValue("البند", "Category", data.categoryLabel, data.documentLanguage))
                    if (data.showPaymentMethod) {
                        rows.add(labelValue("طريقة الدفع", "Method", data.paymentMethodLabel, data.documentLanguage))
                    }
                    if (data.showVatBreakdown) {
                        rows.add(labelValue("قبل الضريبة", "Subtotal", data.subtotalFormatted, data.documentLanguage))
                        rows.add(labelValue("الضريبة (${data.vatPercentLabel})", "VAT (${data.vatPercentLabel})", data.vatFormatted, data.documentLanguage))
                    }
                    y = drawKeyValueSection(canvas, rows, bodyPaint, dividerPaint, MARGIN, y, contentW, isRtl) + 8f
                }

                ReceiptSectionBlock.INSTALLMENT_AND_BALANCE -> {
                    val rows = mutableListOf<String>()
                    if (data.showInstallmentNumber) {
                        rows.add(labelValue("الدفعة", "Installment", data.installmentLabel, data.documentLanguage))
                    }
                    if (data.showRemainingBalance) {
                        rows.add(labelValue("الرصيد المتبقي", "Remaining", data.remainingBalanceFormatted, data.documentLanguage))
                    }
                    if (data.showIssuedBy) {
                        rows.add(labelValue("محرر السند", "Issued By", data.issuedByName, data.documentLanguage))
                    }
                    if (rows.isNotEmpty()) {
                        y = drawKeyValueSection(canvas, rows, boldBodyPaint, dividerPaint, MARGIN, y, contentW, isRtl) + 8f
                    }
                }

                ReceiptSectionBlock.NOTES_AND_FOOTER -> {
                    if (data.showNotes) {
                        if (data.notes.isNotBlank()) {
                            val layout = buildStaticLayout(data.notes, bodyPaint, contentW - 20f, isRtl)
                            canvas.save()
                            canvas.translate(MARGIN + 10f, y)
                            layout.draw(canvas)
                            canvas.restore()
                            y += layout.height + 8f
                        }
                        if (data.footerNote.isNotBlank()) {
                            val fLayout = buildStaticLayout(data.footerNote, mutedPaint, contentW - 20f, isRtl)
                            canvas.save()
                            canvas.translate(MARGIN + 10f, y)
                            fLayout.draw(canvas)
                            canvas.restore()
                            y += fLayout.height + 10f
                        }
                    }
                }

                ReceiptSectionBlock.QR_AND_SIGNATURES -> {
                    if (data.showQrCode || data.showSignature) {
                        val footerY = maxOf(y + 8f, height - MARGIN - 74f).coerceAtMost(height - MARGIN - 64f)
                        canvas.drawLine(MARGIN, footerY, width - MARGIN, footerY, dividerPaint)
                        if (data.showSignature) {
                            val sigLabel = when (data.documentLanguage) {
                                DocumentLanguage.BILINGUAL -> "توقيع المحصل / Collector Signature: ____________"
                                DocumentLanguage.ENGLISH -> "Collector Signature: ________________"
                                DocumentLanguage.ARABIC -> "توقيع المحصل والختم: ________________"
                            }
                            drawTextBlock(canvas, sigLabel, mutedPaint, MARGIN + 8f, footerY + 18f, contentW * 0.6f, isRtl)
                        }
                        if (data.showQrCode) {
                            val qrSize = 46f
                            val qrLeft = if (isRtl) MARGIN + 10f else width - MARGIN - 10f - qrSize
                            drawPseudoQrGrid(canvas, data.qrPayload, qrLeft, footerY + 10f, qrSize, primaryColor)
                        }
                        y = footerY + 64f
                    }
                }
            }
        }
    }

    private fun drawKeyValueSection(
        canvas: Canvas,
        lines: List<String>,
        paint: TextPaint,
        dividerPaint: Paint,
        left: Float,
        startY: Float,
        width: Float,
        isRtl: Boolean
    ): Float {
        var y = startY
        for (line in lines) {
            val layout = buildStaticLayout(line, paint, width - 16f, isRtl)
            canvas.save()
            canvas.translate(left + 8f, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 6f
            canvas.drawLine(left + 8f, y, left + width - 8f, y, dividerPaint)
            y += 6f
        }
        return y
    }

    private fun labelValue(ar: String, en: String, value: String, docLang: DocumentLanguage): String {
        return when (docLang) {
            DocumentLanguage.BILINGUAL -> "$ar ($en): $value"
            DocumentLanguage.ENGLISH -> "$en: $value"
            DocumentLanguage.ARABIC -> "$ar: $value"
        }
    }

    private fun drawTextBlock(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        width: Float,
        isRtl: Boolean
    ) {
        val layout = buildStaticLayout(text, paint, width, isRtl)
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        width: Float,
        isRtl: Boolean
    ): StaticLayout {
        val safeW = width.toInt().coerceAtLeast(60)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setLineSpacing(2f, 1.05f)
            .build()
    }

    private fun drawPseudoQrGrid(
        canvas: Canvas,
        payload: String,
        left: Float,
        top: Float,
        size: Float,
        color: Int
    ) {
        val paint = Paint().apply { this.color = color }
        val cells = 7
        val cell = size / cells
        val hash = payload.hashCode()
        for (r in 0 until cells) {
            for (c in 0 until cells) {
                val isFinder = (r < 2 && c < 2) || (r < 2 && c >= cells - 2) || (r >= cells - 2 && c < 2)
                val bit = ((hash ushr ((r * cells + c) % 31)) and 1) == 1
                if (isFinder || bit) {
                    canvas.drawRect(
                        left + c * cell,
                        top + r * cell,
                        left + (c + 1) * cell - 0.5f,
                        top + (r + 1) * cell - 0.5f,
                        paint
                    )
                }
            }
        }
    }

    private fun loadTypeface(context: Context, settings: CompanySettings, bold: Boolean): Typeface {
        val fontOption = AppFontOption.fromKey(settings.appFontKey)
        if (fontOption == AppFontOption.CUSTOM && settings.customFontPath.isNotBlank()) {
            val file = File(settings.customFontPath)
            if (file.exists()) {
                runCatching {
                    val base = Typeface.createFromFile(file)
                    return if (bold) Typeface.create(base, Typeface.BOLD) else base
                }
            }
        }
        val resId = when (fontOption) {
            AppFontOption.CAIRO -> if (bold) R.font.cairo_bold else R.font.cairo
            AppFontOption.TAJAWAL -> if (bold) R.font.tajawal_bold else R.font.tajawal
            AppFontOption.ALMARAI -> if (bold) R.font.almarai_bold else R.font.almarai
            AppFontOption.READEX_PRO -> if (bold) R.font.readex_pro_bold else R.font.readex_pro
            AppFontOption.AMIRI -> if (bold) R.font.amiri_bold else R.font.amiri
            AppFontOption.SAUDI -> if (bold) R.font.saudi_bold else R.font.saudi
            AppFontOption.SYSTEM, AppFontOption.CUSTOM -> 0
        }
        if (resId != 0) {
            runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()?.let { return it }
        }
        return if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
}
