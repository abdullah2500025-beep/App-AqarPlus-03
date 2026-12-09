package com.example.utils

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.CalendarContract
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AppFontOption
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionEventEntity
import com.example.data.local.OfferMediaHelper
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.ExtraPaymentLineItem
import com.example.data.local.UnitStatus
import com.example.domain.payments.PaymentSequenceInfo
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptTemplateType
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.domain.reports.ReportsAnalyticsSnapshot
import com.example.localization.localizedLabel
import com.example.security.AppSessionGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigDecimal
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ReportExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f
    private const val FOOTER_SPACE = 34f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2f * MARGIN

    const val MIME_PDF = "application/pdf"
    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val MIME_JSON = "application/json"
    const val MIME_PNG = "image/png"
    const val MIME_JPEG = "image/jpeg"

    private val shareMediaSeq = AtomicInteger(0)

    private sealed interface ExcelCell {
        val styleIndex: Int
        val displayLength: Int

        data class Text(val value: String, override val styleIndex: Int) : ExcelCell {
            override val displayLength: Int get() = value.length
        }

        data class Number(val value: Double, override val styleIndex: Int) : ExcelCell {
            override val displayLength: Int get() = 14
        }

        data class Integer(val value: Int, override val styleIndex: Int) : ExcelCell {
            override val displayLength: Int get() = value.toString().length + 3
        }
    }

    private data class FontPair(val regular: Typeface, val bold: Typeface)

    private data class TableColumn(val header: String, val width: Float, val alignment: Layout.Alignment)

    private fun resolveReportFonts(context: Context, settings: CompanySettings): FontPair {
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

        return FontPair(regular = base, bold = bold)
    }

    private fun makeTextPaint(
        color: Int,
        size: Float,
        typeface: Typeface
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.textSize = size
        this.typeface = typeface
        // StaticLayout handles alignment itself; Paint.Align MUST remain LEFT.
        this.textAlign = Paint.Align.LEFT
    }

    private fun buildLayout(
        text: String,
        paint: TextPaint,
        maxWidth: Float,
        isRtl: Boolean,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeWidth = maxWidth.toInt().coerceAtLeast(16)
        val safeText = text.ifEmpty { " " }
        return StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, safeWidth)
            .setAlignment(alignment)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .setLineSpacing(2f, 1.05f)
            .build()
    }

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, leftX: Float, topY: Float) {
        canvas.save()
        canvas.translate(leftX, topY)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawPageFooter(
        canvas: Canvas,
        pageNumber: Int,
        officeName: String,
        dateText: String,
        isRtl: Boolean,
        mutedPaint: TextPaint,
        dividerPaint: Paint
    ) {
        val footerTop = PAGE_HEIGHT - MARGIN - 16f
        canvas.drawLine(MARGIN, footerTop, PAGE_WIDTH - MARGIN, footerTop, dividerPaint)
        val pageLabel = if (isRtl) {
            "صفحة ${Formatters.formatCount(pageNumber)}"
        } else {
            "Page ${Formatters.formatCount(pageNumber)}"
        }
        val brand = officeName.ifBlank { "Aqar Plus" }
        val brandAndDate = "$brand  •  $dateText"
        val halfWidth = CONTENT_WIDTH / 2f

        if (isRtl) {
            val rightLayout = buildLayout(brandAndDate, mutedPaint, halfWidth, isRtl = true, alignment = Layout.Alignment.ALIGN_NORMAL)
            val leftLayout = buildLayout(pageLabel, mutedPaint, halfWidth, isRtl = true, alignment = Layout.Alignment.ALIGN_OPPOSITE)
            drawLayout(canvas, rightLayout, MARGIN + halfWidth, footerTop + 4f)
            drawLayout(canvas, leftLayout, MARGIN, footerTop + 4f)
        } else {
            val leftLayout = buildLayout(brandAndDate, mutedPaint, halfWidth, isRtl = false, alignment = Layout.Alignment.ALIGN_NORMAL)
            val rightLayout = buildLayout(pageLabel, mutedPaint, halfWidth, isRtl = false, alignment = Layout.Alignment.ALIGN_OPPOSITE)
            drawLayout(canvas, leftLayout, MARGIN, footerTop + 4f)
            drawLayout(canvas, rightLayout, MARGIN + halfWidth, footerTop + 4f)
        }
    }

    private fun ensureReportsDir(context: Context): File =
        File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }

    internal fun createUniqueReportFile(
        context: Context,
        prefix: String,
        suffix: String = "",
        ext: String
    ): File {
        val dir = ensureReportsDir(context)
        val stamp = Formatters.formatFileTimestamp()
        val raw = if (suffix.isNotBlank()) "${prefix}_${suffix}_$stamp" else "${prefix}_$stamp"
        val safeBase = Formatters.sanitizeFileName(raw, fallback = "AqarPlus_$stamp")
        var candidate = File(dir, "$safeBase.$ext")
        var counter = 2
        while (candidate.exists()) {
            candidate = File(dir, "${safeBase}_$counter.$ext")
            counter++
        }
        return candidate
    }

    private fun statusLabel(status: PaymentStatus, isRtl: Boolean): String = if (isRtl) {
        status.arabicLabel
    } else {
        when (status) {
            PaymentStatus.PAID -> "Paid"
            PaymentStatus.PENDING -> "Pending"
            PaymentStatus.OVERDUE -> "Overdue"
            PaymentStatus.REVERSED -> "Reversed"
        }
    }

    private fun paymentCategoryLabel(cat: PaymentCategory, isRtl: Boolean): String = if (isRtl) {
        cat.arabicLabel
    } else {
        when (cat) {
            PaymentCategory.RENT -> "Rent"
            PaymentCategory.ADVANCE -> "Advance"
            PaymentCategory.SECURITY_DEPOSIT -> "Security Deposit"
            PaymentCategory.BROKERAGE_FEE -> "Brokerage Fee"
            PaymentCategory.CANCELLATION_FEE -> "Early Termination"
            PaymentCategory.DEBT -> "Remaining Debt"
            PaymentCategory.OTHER_FEE -> "Other Fee"
        }
    }

    private fun paymentMethodLabel(method: com.example.data.local.PaymentMethod, isRtl: Boolean): String = if (isRtl) {
        method.arabicLabel
    } else {
        when (method) {
            com.example.data.local.PaymentMethod.BANK_TRANSFER -> "Bank Transfer"
            com.example.data.local.PaymentMethod.MADA -> "Card / Mada"
            com.example.data.local.PaymentMethod.CASH -> "Cash"
            com.example.data.local.PaymentMethod.CHEQUE -> "Cheque"
            com.example.data.local.PaymentMethod.EJAR_PLATFORM -> "Ejar Platform"
        }
    }

    private fun expenseStatusLabel(status: ExpenseStatus, isRtl: Boolean): String = if (isRtl) {
        status.arabicLabel
    } else {
        when (status) {
            ExpenseStatus.PAID -> "Paid"
            ExpenseStatus.PENDING -> "Pending"
        }
    }

    private fun unitStatusLabel(status: UnitStatus, isRtl: Boolean): String = if (isRtl) {
        status.arabicLabel
    } else {
        when (status) {
            UnitStatus.VACANT -> "Vacant"
            UnitStatus.OCCUPIED -> "Occupied"
            UnitStatus.MAINTENANCE -> "Maintenance"
            UnitStatus.NOT_ELIGIBLE -> "Not Eligible"
        }
    }

    private fun expenseCategoryLabel(cat: com.example.data.local.ExpenseCategory, isRtl: Boolean): String = if (isRtl) {
        cat.arabicLabel
    } else {
        when (cat) {
            com.example.data.local.ExpenseCategory.MAINTENANCE -> "Maintenance"
            com.example.data.local.ExpenseCategory.UTILITIES -> "Utilities"
            com.example.data.local.ExpenseCategory.CLEANING -> "Cleaning"
            com.example.data.local.ExpenseCategory.TAX_FEES -> "Taxes & Fees"
            com.example.data.local.ExpenseCategory.OTHER -> "Other"
        }
    }

    private fun cycleLabel(cycle: com.example.data.local.PaymentCycle, isRtl: Boolean): String = if (isRtl) {
        cycle.arabicLabel
    } else {
        when (cycle) {
            com.example.data.local.PaymentCycle.MONTHLY -> "Monthly"
            com.example.data.local.PaymentCycle.QUARTERLY -> "Quarterly"
            com.example.data.local.PaymentCycle.SEMI_ANNUALLY -> "Semi-Annual"
            com.example.data.local.PaymentCycle.ANNUALLY -> "Annual"
            com.example.data.local.PaymentCycle.CUSTOM -> "Custom"
        }
    }

    suspend fun generateFinancialReportPdf(
        context: Context,
        settings: CompanySettings,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity> = emptyList(),
        legalActions: List<LegalActionEntity> = emptyList(),
        paymentSchedules: List<PaymentScheduleEntity> = emptyList(),
        scheduledInstallments: List<ScheduledInstallmentEntity> = emptyList(),
        paymentCollections: List<PaymentCollectionTransactionEntity> = emptyList(),
        sequenceResolution: PaymentSequenceResolution? = null,
        analyticsSnapshot: ReportsAnalyticsSnapshot? = null
    ): File = withContext(Dispatchers.IO) {
        Formatters.configure(settings.dateFormatPattern, settings.numberFormatMode, settings.languageCode)
        val isRtl = settings.languageCode != "en"
        val fonts = resolveReportFonts(context, settings)
        val pdfDocument = PdfDocument()

        try {
            var pageNumber = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            val reportDateStr = Formatters.formatDate(System.currentTimeMillis())

            val emeraldPaint = Paint().apply {
                color = Color.parseColor("#146342")
                style = Paint.Style.FILL
            }
            val lightEmeraldBg = Paint().apply {
                color = Color.parseColor("#ECFDF5")
                style = Paint.Style.FILL
            }
            val cardBgPaint = Paint().apply {
                color = Color.parseColor("#F8FAFC")
                style = Paint.Style.FILL
            }
            val cardBorderPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val rowAltPaint = Paint().apply {
                color = Color.parseColor("#F8FAFC")
                style = Paint.Style.FILL
            }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 1f
            }

            val titlePaint = makeTextPaint(Color.WHITE, 16.5f, fonts.bold)
            val headerSubPaint = makeTextPaint(Color.parseColor("#D1FAE5"), 10f, fonts.regular)
            val sectionPaint = makeTextPaint(Color.parseColor("#0F172A"), 12.5f, fonts.bold)
            val thPaint = makeTextPaint(Color.WHITE, 9.5f, fonts.bold)
            val bodyPaint = makeTextPaint(Color.parseColor("#1E293B"), 9.5f, fonts.regular)
            val bodyBoldPaint = makeTextPaint(Color.parseColor("#0F172A"), 9.5f, fonts.bold)
            val mutedPaint = makeTextPaint(Color.parseColor("#64748B"), 8.5f, fonts.regular)

            fun startNewPage() {
                drawPageFooter(canvas, pageNumber, settings.officeName, reportDateStr, isRtl, mutedPaint, dividerPaint)
                pdfDocument.finishPage(page)
                pageNumber++
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
            }

            // 1. Header Banner (measured dynamically so logo & wrapped text never collide)
            val logoBitmap = if (settings.receiptShowLogo) loadBitmap(settings.logoPath) else null
            val logoBoxSize = if (logoBitmap != null) 60f else 0f
            val headerPadding = 14f
            val headerTextWidth = CONTENT_WIDTH - headerPadding * 2 - (if (logoBitmap != null) logoBoxSize + 14f else 0f)
            val headerTextLeft = if (isRtl) {
                MARGIN + headerPadding + (if (logoBitmap != null) logoBoxSize + 14f else 0f)
            } else {
                MARGIN + headerPadding
            }

            val officeTitle = settings.officeName.ifBlank {
                if (isRtl) "تقرير إدارة العقارات" else "Property Management Report"
            }
            val subtitleText = if (isRtl) {
                "التقرير المالي الشامل وسجل السندات والصيانة  •  $reportDateStr"
            } else {
                "Comprehensive Financial, Receipts & Maintenance Report  •  $reportDateStr"
            }
            val rawRegInfo = if (settings.receiptShowTaxInfo) {
                listOfNotNull(
                    settings.crNumber.takeIf { it.isNotBlank() }?.let {
                        (if (isRtl) "س.ت: " else "CR: ") + Formatters.formatDisplayDigits(it)
                    },
                    settings.vatNumber.takeIf { it.isNotBlank() }?.let {
                        (if (isRtl) "ضريبي: " else "VAT: ") + Formatters.formatDisplayDigits(it)
                    },
                    settings.companyPhone.takeIf { it.isNotBlank() }?.let {
                        (if (isRtl) "هاتف: " else "Tel: ") + Formatters.formatDisplayDigits(it)
                    }
                ).joinToString("  |  ")
            } else {
                settings.companyPhone.takeIf { it.isNotBlank() }?.let {
                    (if (isRtl) "هاتف: " else "Tel: ") + Formatters.formatDisplayDigits(it)
                } ?: ""
            }

            val titleLayout = buildLayout(officeTitle, titlePaint, headerTextWidth, isRtl)
            val subLayout = buildLayout(subtitleText, headerSubPaint, headerTextWidth, isRtl)
            val regLayout = if (rawRegInfo.isNotBlank()) buildLayout(rawRegInfo, headerSubPaint, headerTextWidth, isRtl) else null
            val addrLayout = if (settings.companyAddress.isNotBlank()) buildLayout(settings.companyAddress, headerSubPaint, headerTextWidth, isRtl) else null

            val totalHeaderTextH = titleLayout.height + 4f + subLayout.height +
                (regLayout?.let { it.height + 3f } ?: 0f) +
                (addrLayout?.let { it.height + 3f } ?: 0f)
            val bannerHeight = maxOf(86f, totalHeaderTextH + headerPadding * 2)

            canvas.drawRoundRect(
                RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + bannerHeight),
                12f,
                12f,
                emeraldPaint
            )

            if (logoBitmap != null) {
                val logoLeft = if (isRtl) MARGIN + headerPadding else PAGE_WIDTH - MARGIN - headerPadding - logoBoxSize
                val logoTop = MARGIN + (bannerHeight - logoBoxSize) / 2f
                canvas.drawBitmap(logoBitmap, null, RectF(logoLeft, logoTop, logoLeft + logoBoxSize, logoTop + logoBoxSize), null)
                logoBitmap.recycle()
            }

            var hy = MARGIN + headerPadding
            drawLayout(canvas, titleLayout, headerTextLeft, hy)
            hy += titleLayout.height + 4f
            drawLayout(canvas, subLayout, headerTextLeft, hy)
            hy += subLayout.height + 3f
            if (regLayout != null) {
                drawLayout(canvas, regLayout, headerTextLeft, hy)
                hy += regLayout.height + 3f
            }
            if (addrLayout != null) {
                drawLayout(canvas, addrLayout, headerTextLeft, hy)
            }

            var y = MARGIN + bannerHeight + 18f

            val resolvedSequence = sequenceResolution ?: PaymentSequenceResolver.resolve(
                payments = payments,
                schedules = paymentSchedules,
                installments = scheduledInstallments,
                collections = paymentCollections,
                customSchedules = emptyList()
            )
            val snapshot = analyticsSnapshot ?: ReportsAnalyticsEngine.build(
                properties = properties,
                units = units,
                tenants = tenants,
                payments = payments,
                expenses = expenses,
                paymentSchedules = paymentSchedules,
                scheduledInstallments = scheduledInstallments,
                paymentCollections = paymentCollections,
                legalActions = legalActions,
                sequenceResolution = resolvedSequence
            )
            val k = snapshot.kpis
            val ledgerRows = ReportsAnalyticsEngine.buildNormalizedLedgerRows(
                snapshot = snapshot,
                sequenceResolution = resolvedSequence,
                tenants = tenants,
                properties = properties,
                units = units
            )
            val cur = settings.currencySymbol

            // 2. Summary Section (Sourced exclusively from ReportsAnalyticsEngine)
            if (settings.reportShowSummaryCards) {
                val secTitle = if (isRtl) "ملخص المحفظة المالية والعقارية" else "Portfolio & Financial Summary"
                val secLayout = buildLayout(secTitle, sectionPaint, CONTENT_WIDTH, isRtl)
                drawLayout(canvas, secLayout, MARGIN, y)
                y += secLayout.height + 8f

                val colW = (CONTENT_WIDTH - 24f) / 2f
                val rightColX = if (isRtl) PAGE_WIDTH - MARGIN - 10f - colW else MARGIN + 10f
                val leftColX = if (isRtl) MARGIN + 10f else PAGE_WIDTH - MARGIN - 10f - colW

                val vacantUnitsCount = units.count { it.statusEnum == UnitStatus.VACANT }
                val notEligibleUnitsCount = units.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
                val summaryPairs = if (isRtl) {
                    listOf(
                        "إجمالي النقد المحصل: ${Formatters.formatAmount(k.grossCashInflowTotal, cur)}" to
                            "الإيراد التشغيلي المحصل: ${Formatters.formatAmount(k.collectedTotal, cur)}",
                        "الإيجار المحصل: ${Formatters.formatAmount(k.rentCollectedTotal, cur)}" to
                            "إيرادات تشغيلية أخرى (سعي/إلغاء/رسوم): ${Formatters.formatAmount(k.otherOperatingCollectedTotal, cur)}",
                        "المستحقات المؤكدة (معلق: ${Formatters.formatAmount(k.pendingTotal, cur)} | متأخر: ${Formatters.formatAmount(k.overdueTotal, cur)})" to
                            "التأمينات المستردة (مستبعدة): ${Formatters.formatAmount(k.securityDepositsCollectedTotal, cur)}",
                        "دفعات مقدمة غير مخصصة: ${Formatters.formatAmount(k.advanceCollectedTotal, cur)}" to
                            "تحصيلات غير مخصصة: ${Formatters.formatAmount(k.unallocatedCollectedTotal, cur)}",
                        "التزامات قيد المراجعة (مستبعدة): ${Formatters.formatAmount(k.pendingReviewExpectedTotal, cur)}" to
                            "صافي الربح التشغيلي: ${Formatters.formatAmount(k.netProfit, cur)}",
                        "المصاريف: ${Formatters.formatAmount(k.expensesTotal, cur)} (مدفوع: ${Formatters.formatAmount(k.paidExpensesTotal, cur)})" to
                            "العقارات: ${Formatters.formatCount(properties.size)} | الوحدات: ${Formatters.formatCount(units.size)} | الشاغرة: ${Formatters.formatCount(vacantUnitsCount)}" +
                            (if (notEligibleUnitsCount > 0) " | غير مؤهلة: ${Formatters.formatCount(notEligibleUnitsCount)}" else "")
                    )
                } else {
                    listOf(
                        "Gross Cash Collected: ${Formatters.formatAmount(k.grossCashInflowTotal, cur)}" to
                            "Operating Collected: ${Formatters.formatAmount(k.collectedTotal, cur)}",
                        "Collected Rent: ${Formatters.formatAmount(k.rentCollectedTotal, cur)}" to
                            "Other Operating Revenue: ${Formatters.formatAmount(k.otherOperatingCollectedTotal, cur)}",
                        "Confirmed Unpaid (Pending: ${Formatters.formatAmount(k.pendingTotal, cur)} | Overdue: ${Formatters.formatAmount(k.overdueTotal, cur)})" to
                            "Security Deposits (Excluded): ${Formatters.formatAmount(k.securityDepositsCollectedTotal, cur)}",
                        "Unallocated Advances: ${Formatters.formatAmount(k.advanceCollectedTotal, cur)}" to
                            "Unallocated Collections: ${Formatters.formatAmount(k.unallocatedCollectedTotal, cur)}",
                        "Pending Review (Excluded): ${Formatters.formatAmount(k.pendingReviewExpectedTotal, cur)}" to
                            "Net Operating Profit: ${Formatters.formatAmount(k.netProfit, cur)}",
                        "Expenses: ${Formatters.formatAmount(k.expensesTotal, cur)} (Paid: ${Formatters.formatAmount(k.paidExpensesTotal, cur)})" to
                            "Properties: ${Formatters.formatCount(properties.size)} | Units: ${Formatters.formatCount(units.size)} | Vacant: ${Formatters.formatCount(vacantUnitsCount)}" +
                            (if (notEligibleUnitsCount > 0) " | Not Eligible: ${Formatters.formatCount(notEligibleUnitsCount)}" else "")
                    )
                }

                val pairLayouts = summaryPairs.map { (c1, c2) ->
                    buildLayout(c1, bodyBoldPaint, colW, isRtl) to buildLayout(c2, bodyPaint, colW, isRtl)
                }
                val boxContentH = pairLayouts.sumOf { (l1, l2) -> maxOf(l1.height, l2.height) + 8 }.toFloat() + 14f

                val boxRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxContentH)
                canvas.drawRoundRect(boxRect, 8f, 8f, lightEmeraldBg)
                canvas.drawRoundRect(boxRect, 8f, 8f, cardBorderPaint)

                var sy = y + 10f
                pairLayouts.forEach { (l1, l2) ->
                    drawLayout(canvas, l1, rightColX, sy)
                    drawLayout(canvas, l2, leftColX, sy)
                    sy += maxOf(l1.height, l2.height) + 8f
                }
                y += boxContentH + 16f
            }

            // 3. Payments & Direct Collections Table
            val payTitle = if (isRtl) {
                "سجل السندات والتحصيلات المعتمدة (${Formatters.formatCount(ledgerRows.size)})"
            } else {
                "Receipts & Collections Ledger (${Formatters.formatCount(ledgerRows.size)})"
            }
            val payTitleLayout = buildLayout(payTitle, sectionPaint, CONTENT_WIDTH, isRtl)
            if (y + payTitleLayout.height + 60f > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                startNewPage()
                y = MARGIN
            }
            drawLayout(canvas, payTitleLayout, MARGIN, y)
            y += payTitleLayout.height + 8f

            // Total width = 531f
            val columns = if (isRtl) {
                listOf(
                    TableColumn("رقم السند", 76f, Layout.Alignment.ALIGN_NORMAL),
                    TableColumn("المستأجر", 112f, Layout.Alignment.ALIGN_NORMAL),
                    TableColumn("البيان / الفئة", 98f, Layout.Alignment.ALIGN_NORMAL),
                    TableColumn("التاريخ", 74f, Layout.Alignment.ALIGN_CENTER),
                    TableColumn("الحالة", 66f, Layout.Alignment.ALIGN_CENTER),
                    TableColumn("المبلغ", 105f, Layout.Alignment.ALIGN_OPPOSITE)
                )
            } else {
                listOf(
                    TableColumn("Receipt #", 76f, Layout.Alignment.ALIGN_NORMAL),
                    TableColumn("Tenant", 112f, Layout.Alignment.ALIGN_NORMAL),
                    TableColumn("Category", 98f, Layout.Alignment.ALIGN_NORMAL),
                    TableColumn("Date", 74f, Layout.Alignment.ALIGN_CENTER),
                    TableColumn("Status", 66f, Layout.Alignment.ALIGN_CENTER),
                    TableColumn("Amount", 105f, Layout.Alignment.ALIGN_OPPOSITE)
                )
            }

            fun columnXPositions(): List<Float> {
                val positions = mutableListOf<Float>()
                if (isRtl) {
                    var cursorRight = PAGE_WIDTH - MARGIN
                    for (col in columns) {
                        cursorRight -= col.width
                        positions.add(cursorRight)
                    }
                } else {
                    var cursorLeft = MARGIN
                    for (col in columns) {
                        positions.add(cursorLeft)
                        cursorLeft += col.width
                    }
                }
                return positions
            }

            val colLefts = columnXPositions()

            fun drawPaymentTableHeader(topY: Float): Float {
                val headerLayouts = columns.map { col ->
                    buildLayout(col.header, thPaint, col.width - 8f, isRtl, col.alignment)
                }
                val h = (headerLayouts.maxOfOrNull { it.height } ?: 14) + 12f
                canvas.drawRect(MARGIN, topY, PAGE_WIDTH - MARGIN, topY + h, emeraldPaint)
                headerLayouts.forEachIndexed { idx, layout ->
                    drawLayout(canvas, layout, colLefts[idx] + 4f, topY + (h - layout.height) / 2f)
                }
                return topY + h
            }

            y = drawPaymentTableHeader(y)

            if (ledgerRows.isEmpty()) {
                val emptyText = if (isRtl) "لا توجد سندات أو تحصيلات مسجلة" else "No payments or collections recorded"
                val emptyLayout = buildLayout(emptyText, mutedPaint, CONTENT_WIDTH - 16f, isRtl, Layout.Alignment.ALIGN_CENTER)
                val rowH = emptyLayout.height + 16f
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, cardBgPaint)
                canvas.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, dividerPaint)
                drawLayout(canvas, emptyLayout, MARGIN + 8f, y + 8f)
                y += rowH
            } else {
                ledgerRows.forEachIndexed { index, row ->
                    val recDisplay = if (row.installmentCode.isNotBlank()) {
                        "${Formatters.formatDisplayDigits(row.receiptNumber)} (${Formatters.formatDisplayDigits(row.installmentCode)})"
                    } else {
                        Formatters.formatDisplayDigits(row.receiptNumber)
                    }
                    val cellValues = listOf(
                        recDisplay,
                        row.tenantName.ifBlank { "-" },
                        paymentCategoryLabel(row.category, isRtl),
                        Formatters.formatDate(row.paidDateMillis ?: row.dueDateMillis),
                        if (isRtl) row.statusAr else row.statusEn,
                        Formatters.formatAmount(row.amount, cur)
                    )
                    val cellLayouts = cellValues.mapIndexed { idx, text ->
                        val paintToUse = when (idx) {
                            3 -> mutedPaint
                            5 -> bodyBoldPaint
                            else -> bodyPaint
                        }
                        buildLayout(text, paintToUse, columns[idx].width - 8f, isRtl, columns[idx].alignment)
                    }
                    val rowH = (cellLayouts.maxOfOrNull { it.height } ?: 14) + 10f

                    if (y + rowH > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                        startNewPage()
                        y = MARGIN
                        y = drawPaymentTableHeader(y)
                    }

                    if (index % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, rowAltPaint)
                    }
                    canvas.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, dividerPaint)

                    cellLayouts.forEachIndexed { idx, layout ->
                        drawLayout(canvas, layout, colLefts[idx] + 4f, y + (rowH - layout.height) / 2f)
                    }
                    y += rowH
                }

                // Separated Totals Footer (never merges Deposits/Advances/Pending with Operating Collected)
                val separatedSummaryLine = if (isRtl) {
                    "إجمالي النقد المحصل: ${Formatters.formatAmount(k.grossCashInflowTotal, cur)} • إجمالي المحصل التشغيلي: ${Formatters.formatAmount(k.collectedTotal, cur)} (إيجار: ${Formatters.formatAmount(k.rentCollectedTotal, cur)} | رسوم أخرى: ${Formatters.formatAmount(k.otherOperatingCollectedTotal, cur)}) • تأمينات مستبعدة: ${Formatters.formatAmount(k.securityDepositsCollectedTotal, cur)} • دفعات مقدمة: ${Formatters.formatAmount(k.advanceCollectedTotal, cur)} • غير مخصص: ${Formatters.formatAmount(k.unallocatedCollectedTotal, cur)} • متبقي مؤكد: ${Formatters.formatAmount(k.expectedTotal, cur)}"
                } else {
                    "Gross Cash Collected: ${Formatters.formatAmount(k.grossCashInflowTotal, cur)} • Operating Collected: ${Formatters.formatAmount(k.collectedTotal, cur)} (Rent: ${Formatters.formatAmount(k.rentCollectedTotal, cur)} | Other Fees: ${Formatters.formatAmount(k.otherOperatingCollectedTotal, cur)}) • Deposits (Excl.): ${Formatters.formatAmount(k.securityDepositsCollectedTotal, cur)} • Advances (Excl.): ${Formatters.formatAmount(k.advanceCollectedTotal, cur)} • Unallocated: ${Formatters.formatAmount(k.unallocatedCollectedTotal, cur)} • Confirmed Unpaid: ${Formatters.formatAmount(k.expectedTotal, cur)}"
                }
                val sepLayout = buildLayout(separatedSummaryLine, bodyBoldPaint, CONTENT_WIDTH - 16f, isRtl)
                val sepH = sepLayout.height + 12f
                if (y + sepH > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                    startNewPage()
                    y = MARGIN
                }
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + sepH, lightEmeraldBg)
                canvas.drawLine(MARGIN, y + sepH, PAGE_WIDTH - MARGIN, y + sepH, dividerPaint)
                drawLayout(canvas, sepLayout, MARGIN + 8f, y + 6f)
                y += sepH
            }

            // 4. Expenses Section
            if (settings.reportShowExpensesSection && expenses.isNotEmpty()) {
                y += 18f
                val expHeaderText = if (isRtl) {
                    "سجل الصيانات والمصاريف (${Formatters.formatCount(expenses.size)})"
                } else {
                    "Maintenance & Expenses (${Formatters.formatCount(expenses.size)})"
                }
                val expHeaderLayout = buildLayout(expHeaderText, sectionPaint, CONTENT_WIDTH, isRtl)
                if (y + expHeaderLayout.height + 40f > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                    startNewPage()
                    y = MARGIN
                }
                drawLayout(canvas, expHeaderLayout, MARGIN, y)
                y += expHeaderLayout.height + 8f

                expenses.forEachIndexed { idx, expense ->
                    val loc = listOf(expense.propertyNameSnapshot, expense.unitNumberSnapshot)
                        .filter { it.isNotBlank() }
                        .joinToString(" - ")
                    val line = buildString {
                        append(expense.title)
                        append(" (").append(expenseCategoryLabel(expense.categoryEnum, isRtl)).append(")")
                        if (loc.isNotBlank()) append("  •  ").append(loc)
                        append("  •  ").append(Formatters.formatAmount(expense.amount, cur))
                        append("  •  ").append(Formatters.formatDate(expense.dateMillis))
                        append("  •  ").append(expenseStatusLabel(expense.statusEnum, isRtl))
                    }
                    val lineLayout = buildLayout(line, bodyPaint, CONTENT_WIDTH - 16f, isRtl)
                    val rowH = lineLayout.height + 10f
                    if (y + rowH > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                        startNewPage()
                        y = MARGIN
                    }
                    if (idx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, rowAltPaint)
                    }
                    canvas.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, dividerPaint)
                    drawLayout(canvas, lineLayout, MARGIN + 8f, y + 5f)
                    y += rowH
                }
            }

            // 5. Tenants & Fees Section
            if (settings.reportShowContractsSection && tenants.isNotEmpty()) {
                y += 18f
                val conHeaderText = if (isRtl) {
                    "ملخص عقود المستأجرين والرسوم المرتبطة (${Formatters.formatCount(tenants.size)})"
                } else {
                    "Tenants & Lease Fees Summary (${Formatters.formatCount(tenants.size)})"
                }
                val conHeaderLayout = buildLayout(conHeaderText, sectionPaint, CONTENT_WIDTH, isRtl)
                if (y + conHeaderLayout.height + 45f > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                    startNewPage()
                    y = MARGIN
                }
                drawLayout(canvas, conHeaderLayout, MARGIN, y)
                y += conHeaderLayout.height + 8f

                tenants.forEachIndexed { idx, tenant ->
                    val line = if (isRtl) {
                        "${tenant.fullName}  |  ${Formatters.formatDisplayDigits(tenant.primaryPhone)}  |  " +
                            "الإيجار: ${Formatters.formatAmount(tenant.rentAmount, cur)} (${cycleLabel(tenant.cycleEnum, true)})  |  " +
                            "سعي: ${Formatters.formatAmount(tenant.brokerageFee, cur)}  |  " +
                            "إلغاء مبكر: ${Formatters.formatAmount(tenant.earlyCancellationFee, cur)}"
                    } else {
                        "${tenant.fullName}  |  ${Formatters.formatDisplayDigits(tenant.primaryPhone)}  |  " +
                            "Rent: ${Formatters.formatAmount(tenant.rentAmount, cur)} (${cycleLabel(tenant.cycleEnum, false)})  |  " +
                            "Brokerage: ${Formatters.formatAmount(tenant.brokerageFee, cur)}  |  " +
                            "Penalty: ${Formatters.formatAmount(tenant.earlyCancellationFee, cur)}"
                    }
                    val lineLayout = buildLayout(line, bodyPaint, CONTENT_WIDTH - 16f, isRtl)
                    val rowH = lineLayout.height + 10f
                    if (y + rowH > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                        startNewPage()
                        y = MARGIN
                    }
                    if (idx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, rowAltPaint)
                    }
                    canvas.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, dividerPaint)
                    drawLayout(canvas, lineLayout, MARGIN + 8f, y + 5f)
                    y += rowH
                }
            }

            // 6. Legal Procedures Reference Section (Zero Debt Duplication)
            if (legalActions.isNotEmpty()) {
                y += 18f
                val legalHeaderText = if (isRtl) {
                    "سجل الإجراءات القانونية والمطالبات (${Formatters.formatCount(legalActions.size)}) — مرجعي دون تكرار للمديونية"
                } else {
                    "Legal Procedures & Claims (${Formatters.formatCount(legalActions.size)}) — Reference Only"
                }
                val legalHeaderLayout = buildLayout(legalHeaderText, sectionPaint, CONTENT_WIDTH, isRtl)
                if (y + legalHeaderLayout.height + 45f > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                    startNewPage()
                    y = MARGIN
                }
                drawLayout(canvas, legalHeaderLayout, MARGIN, y)
                y += legalHeaderLayout.height + 8f

                val tenantMap = tenants.associateBy { it.id }
                legalActions.forEachIndexed { idx, action ->
                    val tenantName = tenantMap[action.tenantId]?.fullName ?: "-"
                    val loc = listOf(action.propertyNameSnapshot, action.unitNumberSnapshot)
                        .filter { it.isNotBlank() }
                        .joinToString(" - ")
                    val line = if (isRtl) {
                        buildString {
                            append(tenantName)
                            append("  |  ").append(action.actionTypeEnum.localizedLabel("ar"))
                            if (action.caseOrRequestNumber.isNotBlank()) append("  |  رقم: ").append(Formatters.formatDisplayDigits(action.caseOrRequestNumber))
                            if (loc.isNotBlank()) append("  |  ").append(loc)
                            if (action.financialPeriodLabel.isNotBlank()) append("  |  الفترة: ").append(action.financialPeriodLabel)
                            append("  |  المطالبة: ").append(Formatters.formatAmount(action.claimedAmount, cur))
                            append("  |  ").append(action.statusEnum.localizedLabel("ar"))
                            append("  |  ").append(Formatters.formatDate(action.actionDateMillis))
                        }
                    } else {
                        buildString {
                            append(tenantName)
                            append("  |  ").append(action.actionTypeEnum.localizedLabel("en"))
                            if (action.caseOrRequestNumber.isNotBlank()) append("  |  Ref: ").append(Formatters.formatDisplayDigits(action.caseOrRequestNumber))
                            if (loc.isNotBlank()) append("  |  ").append(loc)
                            if (action.financialPeriodLabel.isNotBlank()) append("  |  Period: ").append(action.financialPeriodLabel)
                            append("  |  Claim: ").append(Formatters.formatAmount(action.claimedAmount, cur))
                            append("  |  ").append(action.statusEnum.localizedLabel("en"))
                            append("  |  ").append(Formatters.formatDate(action.actionDateMillis))
                        }
                    }
                    val lineLayout = buildLayout(line, bodyPaint, CONTENT_WIDTH - 16f, isRtl)
                    val rowH = lineLayout.height + 10f
                    if (y + rowH > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                        startNewPage()
                        y = MARGIN
                    }
                    if (idx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, rowAltPaint)
                    }
                    canvas.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, dividerPaint)
                    drawLayout(canvas, lineLayout, MARGIN + 8f, y + 5f)
                    y += rowH
                }
            }

            drawPageFooter(canvas, pageNumber, settings.officeName, reportDateStr, isRtl, mutedPaint, dividerPaint)
            pdfDocument.finishPage(page)

            val file = createUniqueReportFile(context, "AqarPlus_Financial_Report", ext = "pdf")
            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
            file
        } finally {
            pdfDocument.close()
        }
    }

    suspend fun generateSingleReceiptPdf(
        context: Context,
        settings: CompanySettings,
        payment: PaymentEntity,
        tenantPhone: String = "",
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
    ): File = withContext(Dispatchers.IO) {
        val effectiveTenant = tenant ?: if (tenantPhone.isNotBlank()) {
            TenantEntity(
                id = payment.tenantId ?: 0L,
                fullName = payment.tenantNameSnapshot,
                primaryPhone = tenantPhone,
                leaseStartMillis = 0L,
                leaseEndMillis = 0L,
                rentAmount = 0.0
            )
        } else null
        val docData = ReceiptDocumentBuilder.build(
            payment = payment,
            settings = settings,
            sequenceInfo = sequenceInfo,
            tenant = effectiveTenant,
            property = property,
            unit = unit,
            linkedUnits = linkedUnits,
            linkedInstallment = linkedInstallment,
            remainingBalanceAmount = remainingBalanceAmount,
            activeEmployeeName = activeEmployeeName,
            sourcePayments = sourcePayments,
            extraItems = extraItems,
            templateOverride = templateOverride,
            languageOverride = languageOverride
        )
        val safeReceipt = Formatters.sanitizeFileName(payment.receiptNumber, fallback = "Receipt")
        val file = createUniqueReportFile(context, "AqarPlus_Receipt", safeReceipt, "pdf")
        ReceiptCanvasRenderer.renderToPdfFile(
            context = context,
            settings = settings,
            data = docData,
            outputFile = file
        )
    }

    suspend fun generateSingleReceiptImage(
        context: Context,
        settings: CompanySettings,
        payment: PaymentEntity,
        tenantPhone: String = "",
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
        languageOverride: DocumentLanguage? = null,
        asJpeg: Boolean = false
    ): File = withContext(Dispatchers.IO) {
        val effectiveTenant = tenant ?: if (tenantPhone.isNotBlank()) {
            TenantEntity(
                id = payment.tenantId ?: 0L,
                fullName = payment.tenantNameSnapshot,
                primaryPhone = tenantPhone,
                leaseStartMillis = 0L,
                leaseEndMillis = 0L,
                rentAmount = 0.0
            )
        } else null
        val docData = ReceiptDocumentBuilder.build(
            payment = payment,
            settings = settings,
            sequenceInfo = sequenceInfo,
            tenant = effectiveTenant,
            property = property,
            unit = unit,
            linkedUnits = linkedUnits,
            linkedInstallment = linkedInstallment,
            remainingBalanceAmount = remainingBalanceAmount,
            activeEmployeeName = activeEmployeeName,
            sourcePayments = sourcePayments,
            extraItems = extraItems,
            templateOverride = templateOverride,
            languageOverride = languageOverride
        )
        val safeReceipt = Formatters.sanitizeFileName(payment.receiptNumber, fallback = "Receipt")
        val ext = if (asJpeg) "jpg" else "png"
        val file = createUniqueReportFile(context, "AqarPlus_Receipt", safeReceipt, ext)
        ReceiptCanvasRenderer.renderToImageFile(
            context = context,
            settings = settings,
            data = docData,
            outputFile = file,
            asJpeg = asJpeg
        )
    }

    suspend fun generateContractsSummaryPdf(
        context: Context,
        settings: CompanySettings,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>
    ): File = withContext(Dispatchers.IO) {
        Formatters.configure(settings.dateFormatPattern, settings.numberFormatMode, settings.languageCode)
        val isRtl = settings.languageCode != "en"
        val fonts = resolveReportFonts(context, settings)
        val pdfDocument = PdfDocument()

        try {
            var pageNumber = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            val reportDateStr = Formatters.formatDate(System.currentTimeMillis())

            val emeraldPaint = Paint().apply { color = Color.parseColor("#146342") }
            val cardBgPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 1f
            }
            val titlePaint = makeTextPaint(Color.WHITE, 16.5f, fonts.bold)
            val subPaint = makeTextPaint(Color.parseColor("#D1FAE5"), 10f, fonts.regular)
            val sectionPaint = makeTextPaint(Color.parseColor("#0F172A"), 12f, fonts.bold)
            val bodyPaint = makeTextPaint(Color.parseColor("#1E293B"), 10f, fonts.regular)
            val mutedPaint = makeTextPaint(Color.parseColor("#475569"), 9f, fonts.regular)

            val logoBitmap = if (settings.receiptShowLogo) loadBitmap(settings.logoPath) else null
            val logoBoxSize = if (logoBitmap != null) 56f else 0f
            val innerPad = 14f
            val headerTextWidth = CONTENT_WIDTH - innerPad * 2 - (if (logoBitmap != null) logoBoxSize + 14f else 0f)
            val headerTextLeft = if (isRtl) {
                MARGIN + innerPad + (if (logoBitmap != null) logoBoxSize + 14f else 0f)
            } else {
                MARGIN + innerPad
            }

            val titleLayout = buildLayout(settings.officeName.ifBlank { "Aqar Plus" }, titlePaint, headerTextWidth, isRtl)
            val sub1 = if (isRtl) {
                "ملخص العقود الإيجارية والضمانات والرسوم  •  $reportDateStr"
            } else {
                "Lease Contracts, Deposits & Fees Summary  •  $reportDateStr"
            }
            val sub2 = if (isRtl) {
                "إجمالي العقود: ${Formatters.formatCount(tenants.size)}  |  نشط: ${Formatters.formatCount(tenants.count { it.isActive })}  |  منتهي/مؤرشف: ${Formatters.formatCount(tenants.count { !it.isActive })}"
            } else {
                "Total Contracts: ${Formatters.formatCount(tenants.size)}  |  Active: ${Formatters.formatCount(tenants.count { it.isActive })}  |  Archived: ${Formatters.formatCount(tenants.count { !it.isActive })}"
            }
            val sub1Layout = buildLayout(sub1, subPaint, headerTextWidth, isRtl)
            val sub2Layout = buildLayout(sub2, subPaint, headerTextWidth, isRtl)
            val bannerHeight = maxOf(82f, titleLayout.height + sub1Layout.height + sub2Layout.height + innerPad * 2 + 8f)

            canvas.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + bannerHeight), 12f, 12f, emeraldPaint)
            if (logoBitmap != null) {
                val logoLeft = if (isRtl) MARGIN + innerPad else PAGE_WIDTH - MARGIN - innerPad - logoBoxSize
                val logoTop = MARGIN + (bannerHeight - logoBoxSize) / 2f
                canvas.drawBitmap(logoBitmap, null, RectF(logoLeft, logoTop, logoLeft + logoBoxSize, logoTop + logoBoxSize), null)
                logoBitmap.recycle()
            }

            var hy = MARGIN + innerPad
            drawLayout(canvas, titleLayout, headerTextLeft, hy)
            hy += titleLayout.height + 4f
            drawLayout(canvas, sub1Layout, headerTextLeft, hy)
            hy += sub1Layout.height + 4f
            drawLayout(canvas, sub2Layout, headerTextLeft, hy)

            var y = MARGIN + bannerHeight + 16f
            val propMap = properties.associateBy { it.id }
            val unitMap = units.associateBy { it.id }
            val cur = settings.currencySymbol
            val now = System.currentTimeMillis()
            val thirtyDays = 30L * 86_400_000L

            if (tenants.isEmpty()) {
                val emptyText = if (isRtl) "لا توجد عقود إيجارية مسجلة حالياً." else "No lease contracts recorded yet."
                val emptyLayout = buildLayout(emptyText, mutedPaint, CONTENT_WIDTH - 24f, isRtl, Layout.Alignment.ALIGN_CENTER)
                val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + emptyLayout.height + 28f)
                canvas.drawRoundRect(rect, 8f, 8f, cardBgPaint)
                canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
                drawLayout(canvas, emptyLayout, MARGIN + 12f, y + 14f)
            } else {
                val cardTextW = CONTENT_WIDTH - 24f
                tenants.forEach { t ->
                    val propName = t.propertyId?.let { propMap[it]?.name } ?: if (isRtl) "غير محدد" else "Unspecified"
                    val unitNum = t.unitId?.let { unitMap[it]?.unitNumber } ?: "-"
                    val statusText = when {
                        !t.isActive || t.leaseEndMillis < now -> if (isRtl) "منتهي / مؤرشف" else "Ended / Archived"
                        (t.leaseEndMillis - now) <= thirtyDays -> if (isRtl) "قريب الانتهاء" else "Expiring Soon"
                        else -> if (isRtl) "ساري / نشط" else "Active"
                    }
                    val paidForTenant = payments.filter { it.tenantId == t.id && it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }

                    val line1 = "${t.fullName}  ($statusText)"
                    val line2 = if (isRtl) {
                        "العقار: $propName  |  الوحدة: $unitNum  |  الجوال: ${Formatters.formatDisplayDigits(t.primaryPhone)}"
                    } else {
                        "Property: $propName  |  Unit: $unitNum  |  Phone: ${Formatters.formatDisplayDigits(t.primaryPhone)}"
                    }
                    val line3 = if (isRtl) {
                        "الفترة: ${Formatters.formatDate(t.leaseStartMillis)} ← ${Formatters.formatDate(t.leaseEndMillis)}  |  الإيجار: ${Formatters.formatAmount(t.rentAmount, cur)} (${cycleLabel(t.cycleEnum, true)})"
                    } else {
                        "Period: ${Formatters.formatDate(t.leaseStartMillis)} → ${Formatters.formatDate(t.leaseEndMillis)}  |  Rent: ${Formatters.formatAmount(t.rentAmount, cur)} (${cycleLabel(t.cycleEnum, false)})"
                    }
                    val line4 = if (isRtl) {
                        "التأمين: ${Formatters.formatAmount(t.securityDeposit, cur)}  |  السعي: ${Formatters.formatAmount(t.brokerageFee, cur)}  |  فسخ مبكر: ${Formatters.formatAmount(t.earlyCancellationFee, cur)}  |  المحصل: ${Formatters.formatAmount(paidForTenant, cur)}"
                    } else {
                        "Deposit: ${Formatters.formatAmount(t.securityDeposit, cur)}  |  Brokerage: ${Formatters.formatAmount(t.brokerageFee, cur)}  |  Penalty: ${Formatters.formatAmount(t.earlyCancellationFee, cur)}  |  Collected: ${Formatters.formatAmount(paidForTenant, cur)}"
                    }

                    val l1 = buildLayout(line1, sectionPaint, cardTextW, isRtl)
                    val l2 = buildLayout(line2, bodyPaint, cardTextW, isRtl)
                    val l3 = buildLayout(line3, mutedPaint, cardTextW, isRtl)
                    val l4 = buildLayout(line4, mutedPaint, cardTextW, isRtl)
                    val cardH = l1.height + l2.height + l3.height + l4.height + 32f

                    if (y + cardH > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                        drawPageFooter(canvas, pageNumber, settings.officeName, reportDateStr, isRtl, mutedPaint, dividerPaint)
                        pdfDocument.finishPage(page)
                        pageNumber++
                        page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                        canvas = page.canvas
                        y = MARGIN
                    }

                    val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + cardH)
                    canvas.drawRoundRect(rect, 8f, 8f, cardBgPaint)
                    canvas.drawRoundRect(rect, 8f, 8f, borderPaint)

                    var cy = y + 10f
                    drawLayout(canvas, l1, MARGIN + 12f, cy)
                    cy += l1.height + 4f
                    drawLayout(canvas, l2, MARGIN + 12f, cy)
                    cy += l2.height + 4f
                    drawLayout(canvas, l3, MARGIN + 12f, cy)
                    cy += l3.height + 4f
                    drawLayout(canvas, l4, MARGIN + 12f, cy)

                    y += cardH + 10f
                }
            }

            drawPageFooter(canvas, pageNumber, settings.officeName, reportDateStr, isRtl, mutedPaint, dividerPaint)
            pdfDocument.finishPage(page)

            val file = createUniqueReportFile(context, "AqarPlus_Contracts_Summary", ext = "pdf")
            FileOutputStream(file).use { pdfDocument.writeTo(it) }
            file
        } finally {
            pdfDocument.close()
        }
    }

    suspend fun generateLegalActionsPdf(
        context: Context,
        settings: CompanySettings,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        legalActions: List<LegalActionEntity>,
        legalActionEvents: List<LegalActionEventEntity>,
        targetTenant: TenantEntity? = null
    ): File = withContext(Dispatchers.IO) {
        Formatters.configure(settings.dateFormatPattern, settings.numberFormatMode, settings.languageCode)
        val isRtl = settings.languageCode != "en"
        val lang = settings.languageCode
        val fonts = resolveReportFonts(context, settings)
        val pdfDocument = PdfDocument()

        try {
            var pageNumber = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            val reportDateStr = Formatters.formatDate(System.currentTimeMillis())
            val cur = settings.currencySymbol

            val emeraldPaint = Paint().apply {
                color = Color.parseColor("#146342")
                style = Paint.Style.FILL
            }
            val lightBgPaint = Paint().apply {
                color = Color.parseColor("#ECFDF5")
                style = Paint.Style.FILL
            }
            val cardBorderPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 1f
            }

            val titlePaint = makeTextPaint(Color.WHITE, 16f, fonts.bold)
            val headerSubPaint = makeTextPaint(Color.parseColor("#D1FAE5"), 10f, fonts.regular)
            val sectionPaint = makeTextPaint(Color.parseColor("#0F172A"), 12.5f, fonts.bold)
            val bodyBoldPaint = makeTextPaint(Color.parseColor("#0F172A"), 10f, fonts.bold)
            val bodyPaint = makeTextPaint(Color.parseColor("#1E293B"), 9.5f, fonts.regular)
            val mutedPaint = makeTextPaint(Color.parseColor("#64748B"), 8.5f, fonts.regular)

            fun startNewPage() {
                drawPageFooter(canvas, pageNumber, settings.officeName, reportDateStr, isRtl, mutedPaint, dividerPaint)
                pdfDocument.finishPage(page)
                pageNumber++
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
            }

            val officeTitle = settings.officeName.ifBlank { if (isRtl) "ملف الإجراءات القانونية" else "Legal Procedures Dossier" }
            val subText = if (targetTenant != null) {
                if (isRtl) "سجل الإجراءات القانونية للمستأجر: ${targetTenant.fullName}  •  $reportDateStr"
                else "Legal Procedures Dossier: ${targetTenant.fullName}  •  $reportDateStr"
            } else {
                if (isRtl) "التقرير الشامل للإجراءات القانونية والمطالبات  •  $reportDateStr"
                else "Comprehensive Legal Procedures & Claims Report  •  $reportDateStr"
            }

            val titleLayout = buildLayout(officeTitle, titlePaint, CONTENT_WIDTH - 28f, isRtl)
            val subLayout = buildLayout(subText, headerSubPaint, CONTENT_WIDTH - 28f, isRtl)
            val bannerH = maxOf(78f, titleLayout.height + subLayout.height + 34f)
            canvas.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + bannerH), 12f, 12f, emeraldPaint)
            drawLayout(canvas, titleLayout, MARGIN + 14f, MARGIN + 14f)
            drawLayout(canvas, subLayout, MARGIN + 14f, MARGIN + 18f + titleLayout.height)

            var y = MARGIN + bannerH + 16f

            val scopedActions = if (targetTenant != null) {
                legalActions.filter { it.tenantId == targetTenant.id }
            } else {
                legalActions
            }.sortedByDescending { it.actionDateMillis }

            val activeCount = scopedActions.count { !it.isClosed }
            val closedCount = scopedActions.count { it.isClosed }
            val claimedSum = scopedActions.sumOf { it.claimedAmount }

            val summaryLine1 = if (isRtl) {
                "إجمالي الإجراءات: ${Formatters.formatCount(scopedActions.size)}  |  النشطة: ${Formatters.formatCount(activeCount)}  |  المغلقة: ${Formatters.formatCount(closedCount)}"
            } else {
                "Total Procedures: ${Formatters.formatCount(scopedActions.size)}  |  Active: ${Formatters.formatCount(activeCount)}  |  Closed: ${Formatters.formatCount(closedCount)}"
            }
            val summaryLine2 = if (isRtl) {
                "إجمالي المطالبات المرتبطة: ${Formatters.formatAmount(claimedSum, cur)} (مرجعي ولا يُضاعف المديونية المالية)"
            } else {
                "Linked Claimed Total: ${Formatters.formatAmount(claimedSum, cur)} (Reference only — no double debt counting)"
            }
            val sL1 = buildLayout(summaryLine1, bodyBoldPaint, CONTENT_WIDTH - 20f, isRtl)
            val sL2 = buildLayout(summaryLine2, mutedPaint, CONTENT_WIDTH - 20f, isRtl)
            val boxH = sL1.height + sL2.height + 24f
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH), 8f, 8f, lightBgPaint)
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH), 8f, 8f, cardBorderPaint)
            drawLayout(canvas, sL1, MARGIN + 10f, y + 10f)
            drawLayout(canvas, sL2, MARGIN + 10f, y + 14f + sL1.height)
            y += boxH + 16f

            val tenantMap = tenants.associateBy { it.id }
            val unitMap = units.associateBy { it.id }
            val propMap = properties.associateBy { it.id }
            val eventsByActionId = legalActionEvents.groupBy { it.legalActionId }

            if (scopedActions.isEmpty()) {
                val emptyLayout = buildLayout(
                    if (isRtl) "لا توجد إجراءات قانونية مسجلة" else "No legal procedures recorded",
                    mutedPaint,
                    CONTENT_WIDTH,
                    isRtl,
                    Layout.Alignment.ALIGN_CENTER
                )
                drawLayout(canvas, emptyLayout, MARGIN, y + 12f)
            } else {
                scopedActions.forEachIndexed { idx, action ->
                    val tenantName = tenantMap[action.tenantId]?.fullName ?: "-"
                    val propName = action.propertyNameSnapshot.ifBlank { action.propertyId?.let { propMap[it]?.name }.orEmpty() }
                    val unitNum = action.unitNumberSnapshot.ifBlank { action.unitId?.let { unitMap[it]?.unitNumber }.orEmpty() }
                    val loc = listOf(propName, unitNum).filter { it.isNotBlank() }.joinToString(" - ")
                    val headerText = "${Formatters.formatCount(idx + 1)}. ${action.title.ifBlank { action.actionTypeEnum.localizedLabel(lang) }} (${action.statusEnum.localizedLabel(lang)})"
                    val headerLayout = buildLayout(headerText, sectionPaint, CONTENT_WIDTH - 16f, isRtl)

                    val detailsText = buildString {
                        if (isRtl) {
                            append("المستأجر: ").append(tenantName)
                            if (loc.isNotBlank()) append("  •  العقار/الوحدة: ").append(loc)
                            if (action.ejarContractNumberSnapshot.isNotBlank()) append("  •  عقد إيجار: ").append(action.ejarContractNumberSnapshot)
                            append("\nالنوع: ").append(action.actionTypeEnum.localizedLabel("ar"))
                            if (action.caseOrRequestNumber.isNotBlank()) append("  •  رقم الطلب/القضية: ").append(Formatters.formatDisplayDigits(action.caseOrRequestNumber))
                            if (action.authorityName.isNotBlank()) append("  •  الجهة المختصة: ").append(action.authorityName)
                            append("\nالمبلغ المطالب به: ").append(Formatters.formatAmount(action.claimedAmount, cur))
                            if (action.financialPeriodLabel.isNotBlank()) append("  •  الفترة المالية: ").append(action.financialPeriodLabel)
                            append("\nتاريخ الإجراء: ").append(Formatters.formatDate(action.actionDateMillis))
                            action.nextFollowUpDateMillis?.let { append("  •  المتابعة القادمة: ").append(Formatters.formatDate(it)) }
                            action.closedAtMillis?.let { append("  •  الإغلاق: ").append(Formatters.formatDate(it)) }
                            if (action.notes.isNotBlank()) append("\nملاحظات: ").append(action.notes)
                        } else {
                            append("Tenant: ").append(tenantName)
                            if (loc.isNotBlank()) append("  •  Unit: ").append(loc)
                            if (action.ejarContractNumberSnapshot.isNotBlank()) append("  •  Ejar #: ").append(action.ejarContractNumberSnapshot)
                            append("\nType: ").append(action.actionTypeEnum.localizedLabel("en"))
                            if (action.caseOrRequestNumber.isNotBlank()) append("  •  Case/Req #: ").append(Formatters.formatDisplayDigits(action.caseOrRequestNumber))
                            if (action.authorityName.isNotBlank()) append("  •  Authority: ").append(action.authorityName)
                            append("\nClaimed: ").append(Formatters.formatAmount(action.claimedAmount, cur))
                            if (action.financialPeriodLabel.isNotBlank()) append("  •  Period: ").append(action.financialPeriodLabel)
                            append("\nAction Date: ").append(Formatters.formatDate(action.actionDateMillis))
                            action.nextFollowUpDateMillis?.let { append("  •  Follow-up: ").append(Formatters.formatDate(it)) }
                            action.closedAtMillis?.let { append("  •  Closed: ").append(Formatters.formatDate(it)) }
                            if (action.notes.isNotBlank()) append("\nNotes: ").append(action.notes)
                        }
                    }
                    val detailsLayout = buildLayout(detailsText, bodyPaint, CONTENT_WIDTH - 20f, isRtl)

                    val actionEvents = eventsByActionId[action.id].orEmpty().sortedBy { it.eventDateMillis }
                    val neededH = headerLayout.height + detailsLayout.height + 32f
                    if (y + neededH > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                        startNewPage()
                        y = MARGIN
                    }

                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + headerLayout.height + detailsLayout.height + 16f, lightBgPaint)
                    drawLayout(canvas, headerLayout, MARGIN + 8f, y + 6f)
                    drawLayout(canvas, detailsLayout, MARGIN + 10f, y + 10f + headerLayout.height)
                    y += headerLayout.height + detailsLayout.height + 20f

                    if (actionEvents.isNotEmpty()) {
                        val tlTitle = buildLayout(
                            if (isRtl) "السجل الزمني للمراحل والنتائج (${Formatters.formatCount(actionEvents.size)}):"
                            else "Chronological Stages & Outcomes (${Formatters.formatCount(actionEvents.size)}):",
                            bodyBoldPaint,
                            CONTENT_WIDTH - 16f,
                            isRtl
                        )
                        if (y + tlTitle.height + 24f > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                            startNewPage()
                            y = MARGIN
                        }
                        drawLayout(canvas, tlTitle, MARGIN + 8f, y)
                        y += tlTitle.height + 4f

                        actionEvents.forEach { ev ->
                            val evText = buildString {
                                append("• ").append(Formatters.formatDate(ev.eventDateMillis))
                                append(" — ").append(ev.eventTitle)
                                append(" [").append(ev.stageStatusEnum.localizedLabel(lang)).append("]")
                                if (ev.resultSummary.isNotBlank()) append(" : ").append(ev.resultSummary)
                                if (ev.notes.isNotBlank()) append(" (").append(ev.notes).append(")")
                            }
                            val evLayout = buildLayout(evText, mutedPaint, CONTENT_WIDTH - 24f, isRtl)
                            if (y + evLayout.height + 10f > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                                startNewPage()
                                y = MARGIN
                            }
                            drawLayout(canvas, evLayout, MARGIN + 14f, y)
                            y += evLayout.height + 4f
                        }
                    }

                    canvas.drawLine(MARGIN, y + 4f, PAGE_WIDTH - MARGIN, y + 4f, dividerPaint)
                    y += 14f
                }
            }

            drawPageFooter(canvas, pageNumber, settings.officeName, reportDateStr, isRtl, mutedPaint, dividerPaint)
            pdfDocument.finishPage(page)

            val suffix = targetTenant?.fullName?.take(20).orEmpty()
            val file = createUniqueReportFile(context, "AqarPlus_Legal_Procedures", suffix = suffix, ext = "pdf")
            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
            file
        } finally {
            pdfDocument.close()
        }
    }

    /**
     * Generates a genuine OOXML (.xlsx) Excel workbook with typed sheets:
     * Summary, Payments, Tenants, Expenses, Properties & Units, and Legal Procedures.
     */
    suspend fun generateExcelWorkbook(
        context: Context,
        settings: CompanySettings,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity> = emptyList(),
        legalActions: List<LegalActionEntity> = emptyList(),
        legalActionEvents: List<LegalActionEventEntity> = emptyList(),
        paymentSchedules: List<PaymentScheduleEntity> = emptyList(),
        scheduledInstallments: List<ScheduledInstallmentEntity> = emptyList(),
        paymentCollections: List<PaymentCollectionTransactionEntity> = emptyList(),
        sequenceResolution: PaymentSequenceResolution? = null,
        analyticsSnapshot: ReportsAnalyticsSnapshot? = null
    ): File = withContext(Dispatchers.IO) {
        Formatters.configure(settings.dateFormatPattern, settings.numberFormatMode, settings.languageCode)
        val isRtl = settings.languageCode != "en"

        val file = createUniqueReportFile(context, "AqarPlus_Financial_Data", ext = "xlsx")

        val resolvedSequence = sequenceResolution ?: PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = paymentSchedules,
            installments = scheduledInstallments,
            collections = paymentCollections,
            customSchedules = emptyList()
        )
        val snapshot = analyticsSnapshot ?: ReportsAnalyticsEngine.build(
            properties = properties,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = paymentSchedules,
            scheduledInstallments = scheduledInstallments,
            paymentCollections = paymentCollections,
            legalActions = legalActions,
            sequenceResolution = resolvedSequence
        )
        val k = snapshot.kpis
        val expensesTotal = k.expensesTotal
        val ledgerRows = ReportsAnalyticsEngine.buildNormalizedLedgerRows(
            snapshot = snapshot,
            sequenceResolution = resolvedSequence,
            tenants = tenants,
            properties = properties,
            units = units
        )

        val styleHeader = 1
        val styleBody = 2
        val styleBodyAlt = 3
        val styleNum = 4
        val styleNumAlt = 5
        val styleInt = 6
        val styleIntAlt = 7
        val styleTotalLabel = 8
        val styleTotalNum = 9

        // Sheet 1: Summary (Sourced exclusively from ReportsAnalyticsEngine)
        val summaryRows = mutableListOf<List<ExcelCell>>(
            listOf(
                ExcelCell.Text(if (isRtl) "البند" else "Item", styleHeader),
                ExcelCell.Text(if (isRtl) "القيمة" else "Value", styleHeader)
            )
        )
        fun addSummaryText(labelAr: String, labelEn: String, value: String, idx: Int) {
            val s = if (idx % 2 == 0) styleBody else styleBodyAlt
            summaryRows.add(listOf(ExcelCell.Text(if (isRtl) labelAr else labelEn, s), ExcelCell.Text(value, s)))
        }
        fun addSummaryInt(labelAr: String, labelEn: String, value: Int, idx: Int) {
            val ls = if (idx % 2 == 0) styleBody else styleBodyAlt
            val vs = if (idx % 2 == 0) styleInt else styleIntAlt
            summaryRows.add(listOf(ExcelCell.Text(if (isRtl) labelAr else labelEn, ls), ExcelCell.Integer(value, vs)))
        }
        fun addSummaryNum(labelAr: String, labelEn: String, value: Double, idx: Int) {
            val ls = if (idx % 2 == 0) styleBody else styleBodyAlt
            val vs = if (idx % 2 == 0) styleNum else styleNumAlt
            summaryRows.add(listOf(ExcelCell.Text(if (isRtl) labelAr else labelEn, ls), ExcelCell.Number(value, vs)))
        }

        addSummaryText("اسم المكتب / الشركة", "Office / Company Name", settings.officeName, 0)
        addSummaryText("المالك", "Owner", settings.ownerName, 1)
        addSummaryText("الهاتف", "Phone", settings.companyPhone, 2)
        addSummaryText("العنوان", "Address", settings.companyAddress, 3)
        addSummaryText("السجل التجاري", "CR Number", settings.crNumber, 4)
        addSummaryText("الرقم الضريبي", "VAT Number", settings.vatNumber, 5)
        addSummaryText("العملة", "Currency", settings.currencySymbol, 6)
        addSummaryText("تاريخ التقرير", "Report Date", Formatters.formatDate(System.currentTimeMillis()), 7)
        addSummaryInt("عدد العقارات", "Properties Count", properties.size, 8)
        addSummaryInt("إجمالي الوحدات", "Total Units", units.size, 9)
        addSummaryInt("الوحدات الشاغرة المتاحة", "Available Vacant Units", units.count { it.statusEnum == UnitStatus.VACANT }, 10)
        addSummaryInt("الوحدات غير المؤهلة للتأجير", "Not Eligible Units", units.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }, 11)
        addSummaryInt("إجمالي المستأجرين", "Total Tenants", tenants.size, 12)
        addSummaryNum("إجمالي النقد المحصل", "Gross Cash Collected", k.grossCashInflowTotal, 13)
        addSummaryNum("الإيجار المحصل", "Collected Rent", k.rentCollectedTotal, 14)
        addSummaryNum("إيرادات تشغيلية أخرى (سعي / إلغاء / رسوم)", "Other Operating Revenue", k.otherOperatingCollectedTotal, 15)
        addSummaryNum("إجمالي الإيرادات التشغيلية المحصلة", "Total Operating Collected", k.collectedTotal, 16)
        addSummaryNum("إجمالي المعلق المؤكد", "Total Pending Confirmed", k.pendingTotal, 16)
        addSummaryNum("إجمالي المتأخر المؤكد", "Total Overdue Confirmed", k.overdueTotal, 17)
        addSummaryNum("التزامات قيد المراجعة (مستبعدة)", "Pending Review Obligations (Excluded)", k.pendingReviewExpectedTotal, 18)
        addSummaryNum("التأمينات المستردة (مستبعدة من الإيراد)", "Security Deposits (Excluded)", k.securityDepositsCollectedTotal, 19)
        addSummaryNum("الدفعات المقدمة غير المخصصة (مستبعدة)", "Unallocated Advances (Excluded)", k.advanceCollectedTotal, 20)
        addSummaryNum("تحصيلات غير مخصصة", "Unallocated Collections", k.unallocatedCollectedTotal, 21)
        addSummaryNum("إجمالي الصيانات والمصاريف", "Total Expenses", expensesTotal, 22)
        addSummaryNum("المصاريف المدفوعة فعلياً", "Paid Expenses", k.paidExpensesTotal, 23)
        summaryRows.add(
            listOf(
                ExcelCell.Text(if (isRtl) "صافي الدخل التشغيلي (التشغيلي المحصل - المصاريف المدفوعة)" else "Net Actual Operating Income", styleTotalLabel),
                ExcelCell.Number(k.netProfit, styleTotalNum)
            )
        )
        addSummaryNum("عمولات السعي المحصلة", "Collected Brokerage Fees", k.brokerageFeesTotal, 25)
        addSummaryNum("رسوم الإلغاء المبكر المحصلة", "Collected Early Termination Fees", k.cancellationFeesTotal, 26)
        addSummaryNum("رسوم تشغيلية أخرى محصلة", "Collected Other Fees", k.otherFeesCollectedTotal, 27)

        // Sheet 2: Payments & Direct Collections
        val paymentHeaders = if (isRtl) {
            listOf("رقم السند", "المستأجر", "العقار", "الوحدة", "الفئة", "المبلغ", "تاريخ الاستحقاق", "تاريخ السداد", "الحالة", "طريقة السداد", "ملاحظات")
        } else {
            listOf("Receipt #", "Tenant", "Property", "Unit", "Category", "Amount", "Due Date", "Paid Date", "Status", "Method", "Notes")
        }
        val paymentRows = mutableListOf<List<ExcelCell>>(paymentHeaders.map { ExcelCell.Text(it, styleHeader) })
        ledgerRows.forEachIndexed { idx, row ->
            val st = if (idx % 2 == 0) styleBody else styleBodyAlt
            val nt = if (idx % 2 == 0) styleNum else styleNumAlt
            val recDisplay = if (row.installmentCode.isNotBlank()) "${row.receiptNumber} (${row.installmentCode})" else row.receiptNumber
            paymentRows.add(
                listOf(
                    ExcelCell.Text(recDisplay, st),
                    ExcelCell.Text(row.tenantName, st),
                    ExcelCell.Text(row.propertyName, st),
                    ExcelCell.Text(row.unitNumber, st),
                    ExcelCell.Text(paymentCategoryLabel(row.category, isRtl), st),
                    ExcelCell.Number(row.amount, nt),
                    ExcelCell.Text(Formatters.formatDate(row.dueDateMillis), st),
                    ExcelCell.Text(row.paidDateMillis?.let { Formatters.formatDate(it) } ?: "-", st),
                    ExcelCell.Text(if (isRtl) row.statusAr else row.statusEn, st),
                    ExcelCell.Text(paymentMethodLabel(row.paymentMethod, isRtl), st),
                    ExcelCell.Text(row.notes, st)
                )
            )
        }
        if (ledgerRows.isNotEmpty()) {
            fun addSeparatedTotalRow(labelAr: String, labelEn: String, amount: Double) {
                paymentRows.add(
                    listOf(
                        ExcelCell.Text(if (isRtl) labelAr else labelEn, styleTotalLabel),
                        ExcelCell.Text("", styleTotalLabel),
                        ExcelCell.Text("", styleTotalLabel),
                        ExcelCell.Text("", styleTotalLabel),
                        ExcelCell.Text("", styleTotalLabel),
                        ExcelCell.Number(amount, styleTotalNum),
                        ExcelCell.Text("", styleTotalLabel),
                        ExcelCell.Text("", styleTotalLabel),
                        ExcelCell.Text("", styleTotalLabel),
                        ExcelCell.Text("", styleTotalLabel),
                        ExcelCell.Text("", styleTotalLabel)
                    )
                )
            }
            addSeparatedTotalRow("إجمالي النقد المحصل", "Gross Cash Collected", k.grossCashInflowTotal)
            addSeparatedTotalRow("إجمالي الإيرادات التشغيلية المحصلة (إيجار + رسوم)", "Total Operating Collected (Rent + Fees)", k.collectedTotal)
            addSeparatedTotalRow("إجمالي الإيجار المحصل", "Collected Rent Total", k.rentCollectedTotal)
            addSeparatedTotalRow("إيرادات تشغيلية أخرى محصلة", "Other Operating Revenue Collected", k.otherOperatingCollectedTotal)
            addSeparatedTotalRow("التأمينات المستردة (مستبعدة من الإيراد)", "Security Deposits (Excluded)", k.securityDepositsCollectedTotal)
            addSeparatedTotalRow("الدفعات المقدمة غير المخصصة (مستبعدة)", "Unallocated Advances (Excluded)", k.advanceCollectedTotal)
            addSeparatedTotalRow("تحصيلات غير مخصصة", "Unallocated Collections", k.unallocatedCollectedTotal)
            addSeparatedTotalRow("المستحقات المؤكدة غير المسددة (معلق + متأخر)", "Confirmed Unpaid (Pending + Overdue)", k.expectedTotal)
        }

        // Sheet 3: Tenants
        val tenantHeaders = if (isRtl) {
            listOf("اسم المستأجر", "الجوال الأساسي", "جوال الطوارئ", "رقم الهوية", "رقم عقد إيجار", "بداية العقد", "نهاية العقد", "الإيجار", "دورة السداد", "التأمين", "عمولة السعي", "رسوم الإلغاء المبكر", "الحالة")
        } else {
            listOf("Tenant Name", "Primary Phone", "Emergency Phone", "ID Number", "Ejar Contract #", "Lease Start", "Lease End", "Rent", "Cycle", "Deposit", "Brokerage Fee", "Termination Fee", "Status")
        }
        val tenantRows = mutableListOf<List<ExcelCell>>(tenantHeaders.map { ExcelCell.Text(it, styleHeader) })
        tenants.forEachIndexed { idx, t ->
            val st = if (idx % 2 == 0) styleBody else styleBodyAlt
            val nt = if (idx % 2 == 0) styleNum else styleNumAlt
            tenantRows.add(
                listOf(
                    ExcelCell.Text(t.fullName, st),
                    ExcelCell.Text(t.primaryPhone, st),
                    ExcelCell.Text(t.secondaryPhone, st),
                    ExcelCell.Text(t.nationalIdNumber, st),
                    ExcelCell.Text(t.ejarContractNumber, st),
                    ExcelCell.Text(Formatters.formatDate(t.leaseStartMillis), st),
                    ExcelCell.Text(Formatters.formatDate(t.leaseEndMillis), st),
                    ExcelCell.Number(t.rentAmount, nt),
                    ExcelCell.Text(cycleLabel(t.cycleEnum, isRtl), st),
                    ExcelCell.Number(t.securityDeposit, nt),
                    ExcelCell.Number(t.brokerageFee, nt),
                    ExcelCell.Number(t.earlyCancellationFee, nt),
                    ExcelCell.Text(
                        if (t.isActive) (if (isRtl) "نشط" else "Active") else (if (isRtl) "منتهي" else "Ended"),
                        st
                    )
                )
            )
        }

        // Sheet 4: Expenses
        val expenseHeaders = if (isRtl) {
            listOf("البيان", "الفئة", "العقار", "الوحدة", "المبلغ", "التاريخ", "المورد / الفني", "الحالة", "ملاحظات")
        } else {
            listOf("Title", "Category", "Property", "Unit", "Amount", "Date", "Vendor", "Status", "Notes")
        }
        val expenseRows = mutableListOf<List<ExcelCell>>(expenseHeaders.map { ExcelCell.Text(it, styleHeader) })
        expenses.forEachIndexed { idx, e ->
            val st = if (idx % 2 == 0) styleBody else styleBodyAlt
            val nt = if (idx % 2 == 0) styleNum else styleNumAlt
            expenseRows.add(
                listOf(
                    ExcelCell.Text(e.title, st),
                    ExcelCell.Text(expenseCategoryLabel(e.categoryEnum, isRtl), st),
                    ExcelCell.Text(e.propertyNameSnapshot, st),
                    ExcelCell.Text(e.unitNumberSnapshot, st),
                    ExcelCell.Number(e.amount, nt),
                    ExcelCell.Text(Formatters.formatDate(e.dateMillis), st),
                    ExcelCell.Text(e.vendorName, st),
                    ExcelCell.Text(expenseStatusLabel(e.statusEnum, isRtl), st),
                    ExcelCell.Text(e.notes, st)
                )
            )
        }
        if (expenses.isNotEmpty()) {
            expenseRows.add(
                listOf(
                    ExcelCell.Text(if (isRtl) "الإجمالي" else "Total", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Number(expensesTotal, styleTotalNum),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel)
                )
            )
        }

        // Sheet 5: Properties & Units
        val propMap = properties.associateBy { it.id }
        val unitHeaders = if (isRtl) {
            listOf("العقار", "الموقع", "رقم الوحدة", "الدور", "الحالة", "الإيجار الأساسي", "دورة الإيجار", "ملاحظات")
        } else {
            listOf("Property", "Location", "Unit #", "Floor", "Status", "Base Rent", "Rent Basis", "Notes")
        }
        val unitRows = mutableListOf<List<ExcelCell>>(unitHeaders.map { ExcelCell.Text(it, styleHeader) })
        units.forEachIndexed { idx, u ->
            val prop = propMap[u.propertyId]
            val st = if (idx % 2 == 0) styleBody else styleBodyAlt
            val nt = if (idx % 2 == 0) styleNum else styleNumAlt
            val unitStatus = unitStatusLabel(u.statusEnum, isRtl)
            val basis = if (isRtl) u.rentBasisEnum.arabicLabel else (if (u.rentBasisEnum.name == "ANNUAL") "Annual" else "Monthly")
            unitRows.add(
                listOf(
                    ExcelCell.Text(prop?.name ?: "-", st),
                    ExcelCell.Text(prop?.location ?: "-", st),
                    ExcelCell.Text(u.unitNumber, st),
                    ExcelCell.Text(u.floor, st),
                    ExcelCell.Text(unitStatus, st),
                    ExcelCell.Number(u.rentAmount, nt),
                    ExcelCell.Text(basis, st),
                    ExcelCell.Text(u.notes, st)
                )
            )
        }

        // Sheet 6: Legal Procedures (Reference only - never duplicates debt in Summary)
        val tenantMap = tenants.associateBy { it.id }
        val eventsCountByActionId = legalActionEvents.groupingBy { it.legalActionId }.eachCount()
        val legalHeaders = if (isRtl) {
            listOf(
                "المستأجر", "العقار", "الوحدة", "نوع الإجراء", "العنوان", "رقم الطلب / القضية",
                "الجهة المختصة", "الفترة المالية", "المبلغ المطالب به", "تاريخ الإجراء",
                "المتابعة القادمة", "الحالة", "عدد المراحل", "ملاحظات"
            )
        } else {
            listOf(
                "Tenant", "Property", "Unit", "Procedure Type", "Title", "Case / Req #",
                "Authority", "Financial Period", "Claimed Amount", "Action Date",
                "Next Follow-up", "Status", "Stages Count", "Notes"
            )
        }
        val legalRows = mutableListOf<List<ExcelCell>>(legalHeaders.map { ExcelCell.Text(it, styleHeader) })
        legalActions.forEachIndexed { idx, la ->
            val st = if (idx % 2 == 0) styleBody else styleBodyAlt
            val nt = if (idx % 2 == 0) styleNum else styleNumAlt
            val itSt = if (idx % 2 == 0) styleInt else styleIntAlt
            val tenantName = tenantMap[la.tenantId]?.fullName ?: "-"
            val propName = la.propertyNameSnapshot.ifBlank { la.propertyId?.let { propMap[it]?.name } ?: "-" }
            legalRows.add(
                listOf(
                    ExcelCell.Text(tenantName, st),
                    ExcelCell.Text(propName, st),
                    ExcelCell.Text(la.unitNumberSnapshot.ifBlank { "-" }, st),
                    ExcelCell.Text(la.actionTypeEnum.localizedLabel(settings.languageCode), st),
                    ExcelCell.Text(la.title, st),
                    ExcelCell.Text(la.caseOrRequestNumber, st),
                    ExcelCell.Text(la.authorityName, st),
                    ExcelCell.Text(la.financialPeriodLabel, st),
                    ExcelCell.Number(la.claimedAmount, nt),
                    ExcelCell.Text(Formatters.formatDate(la.actionDateMillis), st),
                    ExcelCell.Text(la.nextFollowUpDateMillis?.let { Formatters.formatDate(it) } ?: "-", st),
                    ExcelCell.Text(la.statusEnum.localizedLabel(settings.languageCode), st),
                    ExcelCell.Integer(eventsCountByActionId[la.id] ?: 0, itSt),
                    ExcelCell.Text(la.notes, st)
                )
            )
        }
        if (legalActions.isNotEmpty()) {
            legalRows.add(
                listOf(
                    ExcelCell.Text(
                        if (isRtl) "إجمالي المطالبات (مرجعي - غير مكرر)" else "Total Claims (Reference Only)",
                        styleTotalLabel
                    ),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Number(legalActions.sumOf { it.claimedAmount }, styleTotalNum),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel),
                    ExcelCell.Text("", styleTotalLabel)
                )
            )
        }

        val sheetNames = if (isRtl) {
            listOf(
                "الملخص المالي",
                "السندات والمدفوعات",
                "المستأجرين والرسوم",
                "الصيانات والمصاريف",
                "العقارات والوحدات",
                "الإجراءات القانونية"
            )
        } else {
            listOf(
                "Financial Summary",
                "Receipts & Payments",
                "Tenants & Leases",
                "Maintenance & Expenses",
                "Properties & Units",
                "Legal Procedures"
            )
        }

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml(6))
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml(sheetNames))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml(6))
            writeZipEntry(zip, "xl/styles.xml", stylesXml(isRtl))
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", worksheetXml(summaryRows, isRtl))
            writeZipEntry(zip, "xl/worksheets/sheet2.xml", worksheetXml(paymentRows, isRtl))
            writeZipEntry(zip, "xl/worksheets/sheet3.xml", worksheetXml(tenantRows, isRtl))
            writeZipEntry(zip, "xl/worksheets/sheet4.xml", worksheetXml(expenseRows, isRtl))
            writeZipEntry(zip, "xl/worksheets/sheet5.xml", worksheetXml(unitRows, isRtl))
            writeZipEntry(zip, "xl/worksheets/sheet6.xml", worksheetXml(legalRows, isRtl))
        }
        file
    }

    private fun prepareStartIntent(context: Context, intent: Intent): Intent {
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return intent
    }

    private fun startExternalIntent(context: Context, intent: Intent) {
        prepareStartIntent(context, intent)
        AppSessionGuard.markExternalFlowStarting()
        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            AppSessionGuard.cancelPendingExternalFlow()
            throw t
        }
    }

    fun openFile(context: Context, file: File, mimeType: String): Boolean {
        val readableFile = com.example.storage.LocalFileCryptoEngine.materializeReadableFile(context, file)
            ?: return false
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", readableFile)
            val resolvedMime = mimeType.ifBlank { "*/*" }
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolvedMime)
                clipData = ClipData.newRawUri(readableFile.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            prepareStartIntent(context, viewIntent)
            val chooser = Intent.createChooser(viewIntent, readableFile.name).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startExternalIntent(context, chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String): Boolean {
        val readableFile = com.example.storage.LocalFileCryptoEngine.materializeReadableFile(context, file)
            ?: return false
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", readableFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, title)
                clipData = ClipData.newRawUri(readableFile.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            prepareStartIntent(context, intent)
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startExternalIntent(context, chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareViaEmail(
        context: Context,
        file: File? = null,
        mimeType: String = MIME_PDF,
        subject: String,
        body: String,
        recipientEmail: String = ""
    ): Boolean {
        val readableFile = file?.let {
            com.example.storage.LocalFileCryptoEngine.materializeReadableFile(context, it)
        }
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = if (readableFile != null && readableFile.exists()) mimeType else "text/plain"
                if (recipientEmail.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
                }
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                if (readableFile != null && readableFile.exists()) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", readableFile)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri(readableFile.name, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            prepareStartIntent(context, intent)
            val chooser = Intent.createChooser(
                intent,
                if (Formatters.isRtl()) "إرسال عبر البريد الإلكتروني" else "Send via Email"
            ).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startExternalIntent(context, chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareToWhatsAppOrChooser(context: Context, file: File, mimeType: String, message: String): Boolean {
        val readableFile = com.example.storage.LocalFileCryptoEngine.materializeReadableFile(context, file)
            ?: return false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", readableFile)
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                setPackage(pkg)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, message)
                clipData = ClipData.newRawUri(readableFile.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                startExternalIntent(context, waIntent)
                return true
            } catch (_: Exception) {
            }
        }
        return shareFile(context, readableFile, mimeType, message)
    }

    data class FailedMediaAttachment(
        val rawPath: String,
        val displayName: String,
        val reason: String
    )

    data class PreparedMediaItem(
        val file: File,
        val uri: Uri,
        val mimeType: String,
        val isVideo: Boolean
    )

    sealed class OfferSharePreparation {
        data class TextOnly(val intent: Intent) : OfferSharePreparation()
        data class WithMedia(
            val baseIntent: Intent,
            val items: List<PreparedMediaItem>
        ) : OfferSharePreparation()
        data class AttachmentError(
            val failedItems: List<FailedMediaAttachment>,
            val validItems: List<PreparedMediaItem>,
            val message: String
        ) : OfferSharePreparation()
    }

    sealed class OfferShareResult {
        data class Success(val attachedCount: Int, val targetPackage: String? = null) : OfferShareResult()
        data class AttachmentFailure(
            val failedItems: List<FailedMediaAttachment>,
            val message: String
        ) : OfferShareResult()
        data class NoTargetApp(val message: String) : OfferShareResult()
    }

    private fun resolveShareableFileAndUri(context: Context, rawPath: String): Pair<PreparedMediaItem?, FailedMediaAttachment?> {
        val isRtl = Formatters.isRtl()
        val trimmed = rawPath.trim()
        if (trimmed.isBlank()) {
            return null to FailedMediaAttachment(
                rawPath,
                if (isRtl) "ملف غير معروف" else "Unknown file",
                if (isRtl) "مسار المرفق فارغ" else "Attachment path is empty"
            )
        }
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return null to FailedMediaAttachment(
                rawPath,
                trimmed.substringAfterLast('/'),
                if (isRtl) "الروابط النصية غير صالحة كمرفق وسائط فعلي" else "URL links are not valid local media attachments"
            )
        }

        val sourceFile = if (trimmed.startsWith("file://", ignoreCase = true)) {
            Uri.parse(trimmed).path?.let { File(it) } ?: File(trimmed)
        } else {
            File(trimmed)
        }
        val displayName = sourceFile.name.ifBlank { if (isRtl) "ملف مرفق" else "Attachment" }

        if (!sourceFile.exists() || !sourceFile.isFile) {
            return null to FailedMediaAttachment(
                rawPath,
                displayName,
                if (isRtl) "الملف غير موجود على الجهاز (ربما تم حذفه أو نقله)" else "File not found on device (may have been deleted or moved)"
            )
        }
        if (!sourceFile.canRead()) {
            return null to FailedMediaAttachment(
                rawPath,
                displayName,
                if (isRtl) "لا توجد صلاحية لقراءة الملف" else "No permission to read file"
            )
        }
        if (sourceFile.length() <= 0L) {
            return null to FailedMediaAttachment(
                rawPath,
                displayName,
                if (isRtl) "الملف فارغ أو تالف (0 بايت)" else "File is empty or corrupted (0 bytes)"
            )
        }

        val readableSource = com.example.storage.LocalFileCryptoEngine.materializeReadableFile(context, sourceFile)
            ?: return null to FailedMediaAttachment(
                rawPath,
                displayName,
                if (isRtl) "تعذر فك تشفير الملف أو تجهيزه للمشاركة" else "Unable to decrypt or prepare file for sharing"
            )

        val authority = "${context.packageName}.fileprovider"
        val shareableFile = try {
            FileProvider.getUriForFile(context, authority, readableSource)
            readableSource
        } catch (_: IllegalArgumentException) {
            // Copy external app file into cacheDir/shared_media so FileProvider serves a valid content:// URI
            val sharedDir = File(context.cacheDir, "shared_media").apply { if (!exists()) mkdirs() }
            val ext = readableSource.extension.ifBlank { if (OfferMediaHelper.isVideoPath(readableSource.name)) "mp4" else "jpg" }
            val seq = shareMediaSeq.incrementAndGet()
            val copied = File(sharedDir, "media_${System.currentTimeMillis()}_${seq}_${readableSource.nameWithoutExtension.take(16)}.$ext")
            val copySuccess = runCatching {
                readableSource.inputStream().use { input ->
                    copied.outputStream().use { output -> input.copyTo(output) }
                }
                copied.exists() && copied.length() > 0L
            }.getOrDefault(false)
            if (!copySuccess) {
                return null to FailedMediaAttachment(
                    rawPath,
                    displayName,
                    if (isRtl) "تعذر تجهيز الملف للمشاركة عبر FileProvider" else "Unable to prepare file for sharing"
                )
            }
            copied
        }

        val contentUri = runCatching {
            FileProvider.getUriForFile(context, authority, shareableFile)
        }.getOrNull()

        if (contentUri == null || contentUri.scheme != "content") {
            return null to FailedMediaAttachment(
                rawPath,
                displayName,
                if (isRtl) "تعذر إنشاء رابط محتوى آمن (content://) للملف" else "Unable to create secure content:// URI for file"
            )
        }

        val isVideo = OfferMediaHelper.isVideoPath(shareableFile.name)
        val mime = OfferMediaHelper.inferMediaMimeType(shareableFile.name)
        return PreparedMediaItem(
            file = shareableFile,
            uri = contentUri,
            mimeType = mime,
            isVideo = isVideo
        ) to null
    }

    fun prepareOfferShareIntent(
        context: Context,
        message: String,
        mediaPaths: List<String>,
        subject: String = if (Formatters.isRtl()) "عرض عقاري مميز" else "Featured Property Offer"
    ): OfferSharePreparation {
        val isRtl = Formatters.isRtl()
        val nonBlankPaths = mediaPaths.map { it.trim() }.filter { it.isNotBlank() }
        if (nonBlankPaths.isEmpty()) {
            val textIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_SUBJECT, subject)
            }
            return OfferSharePreparation.TextOnly(textIntent)
        }

        val prepared = mutableListOf<PreparedMediaItem>()
        val failed = mutableListOf<FailedMediaAttachment>()

        // Preserve exact input order
        for (path in nonBlankPaths) {
            val (item, err) = resolveShareableFileAndUri(context, path)
            if (item != null) {
                prepared.add(item)
            } else if (err != null) {
                failed.add(err)
            }
        }

        if (failed.isNotEmpty()) {
            val details = failed.joinToString("\n") { "• ${it.displayName}: ${it.reason}" }
            return OfferSharePreparation.AttachmentError(
                failedItems = failed,
                validItems = prepared,
                message = if (isRtl) {
                    "تعذر إرفاق ${failed.size} من الملفات المحددة:\n$details"
                } else {
                    "Failed to attach ${failed.size} selected file(s):\n$details"
                }
            )
        }

        val uris = ArrayList<Uri>(prepared.map { it.uri })
        val mimeTypesArray = prepared.map { it.mimeType }.distinct().toTypedArray()

        val baseIntent = if (prepared.size == 1) {
            val single = prepared.first()
            Intent(Intent.ACTION_SEND).apply {
                type = single.mimeType
                putExtra(Intent.EXTRA_STREAM, single.uri)
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                clipData = ClipData(
                    ClipDescription(single.file.name, arrayOf(single.mimeType)),
                    ClipData.Item(single.uri)
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val allImages = prepared.all { !it.isVideo }
            val allVideos = prepared.all { it.isVideo }
            val commonType = when {
                allImages -> "image/*"
                allVideos -> "video/*"
                else -> "*/*"
            }
            val clip = ClipData(
                ClipDescription(subject, mimeTypesArray.ifEmpty { arrayOf(commonType) }),
                ClipData.Item(uris.first())
            ).apply {
                uris.drop(1).forEach { uri -> addItem(ClipData.Item(uri)) }
            }
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = commonType
                if (mimeTypesArray.isNotEmpty()) {
                    putExtra(Intent.EXTRA_MIME_TYPES, mimeTypesArray)
                }
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        return OfferSharePreparation.WithMedia(baseIntent = baseIntent, items = prepared)
    }

    private fun grantUriPermissionsForIntent(context: Context, intent: Intent, uris: List<Uri>, explicitPackage: String? = null) {
        if (uris.isEmpty()) return
        if (!explicitPackage.isNullOrBlank()) {
            uris.forEach { uri ->
                runCatching { context.grantUriPermission(explicitPackage, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
            return
        }
        val resolved = runCatching {
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrDefault(emptyList())
        resolved.forEach { info ->
            val pkg = info.activityInfo?.packageName ?: return@forEach
            uris.forEach { uri ->
                runCatching { context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
        }
    }

    private fun formatWhatsAppJid(phone: String): String? {
        val digits = Formatters.toLatinDigits(phone).filter { it.isDigit() }
        if (digits.isBlank()) return null
        val intl = if (digits.startsWith("0") && digits.length == 10) "966${digits.drop(1)}" else digits
        return "$intl@s.whatsapp.net"
    }

    fun shareOfferToWhatsApp(
        context: Context,
        message: String,
        mediaPaths: List<String>,
        targetPhone: String = "",
        preferChooser: Boolean = false
    ): OfferShareResult {
        return when (val prep = prepareOfferShareIntent(context, message, mediaPaths)) {
            is OfferSharePreparation.AttachmentError -> {
                OfferShareResult.AttachmentFailure(
                    failedItems = prep.failedItems,
                    message = prep.message
                )
            }
            is OfferSharePreparation.TextOnly -> {
                if (preferChooser) {
                    val isRtl = Formatters.isRtl()
                    val chooser = Intent.createChooser(
                        prep.intent,
                        if (isRtl) "مشاركة العرض العقاري" else "Share Property Offer"
                    )
                    try {
                        startExternalIntent(context, chooser)
                        OfferShareResult.Success(attachedCount = 0, targetPackage = null)
                    } catch (_: Exception) {
                        OfferShareResult.NoTargetApp(
                            if (isRtl) "لم يتم العثور على تطبيق مراسلة متاح على الجهاز" else "No messaging app found on device"
                        )
                    }
                } else {
                    shareTextToWhatsApp(context, message, targetPhone)
                    OfferShareResult.Success(attachedCount = 0, targetPackage = "whatsapp")
                }
            }
            is OfferSharePreparation.WithMedia -> {
                val isRtl = Formatters.isRtl()
                val uris = prep.items.map { it.uri }
                val jid = formatWhatsAppJid(targetPhone)

                if (!preferChooser) {
                    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
                        val pkgIntent = Intent(prep.baseIntent).apply {
                            setPackage(pkg)
                            if (!jid.isNullOrBlank()) {
                                putExtra("jid", jid)
                            }
                        }
                        prepareStartIntent(context, pkgIntent)
                        grantUriPermissionsForIntent(context, pkgIntent, uris, explicitPackage = pkg)
                        val canHandle = runCatching {
                            pkgIntent.resolveActivity(context.packageManager) != null
                        }.getOrDefault(false)
                        if (canHandle) {
                            try {
                                startExternalIntent(context, pkgIntent)
                                return OfferShareResult.Success(attachedCount = prep.items.size, targetPackage = pkg)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }

                val fallback = Intent(prep.baseIntent).apply { setPackage(null) }
                grantUriPermissionsForIntent(context, fallback, uris)
                val chooser = Intent.createChooser(
                    fallback,
                    if (isRtl) "مشاركة العرض مع الوسائط (${prep.items.size})" else "Share Offer with Media (${prep.items.size})"
                ).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    startExternalIntent(context, chooser)
                    OfferShareResult.Success(attachedCount = prep.items.size, targetPackage = null)
                } catch (_: Exception) {
                    OfferShareResult.NoTargetApp(
                        if (isRtl) "لم يتم العثور على تطبيق مراسلة يدعم مشاركة الصور والفيديو" else "No messaging app found supporting photos/videos"
                    )
                }
            }
        }
    }

    fun shareOfferToChooser(
        context: Context,
        message: String,
        mediaPaths: List<String>
    ): OfferShareResult = shareOfferToWhatsApp(
        context = context,
        message = message,
        mediaPaths = mediaPaths,
        targetPhone = "",
        preferChooser = true
    )

    fun shareTextToWhatsApp(
        context: Context,
        message: String,
        targetPhone: String = ""
    ) {
        val digits = Formatters.toLatinDigits(targetPhone).filter { it.isDigit() }
        if (digits.isNotBlank()) {
            val intl = if (digits.startsWith("0") && digits.length == 10) "966${digits.drop(1)}" else digits
            val uri = Uri.parse("https://wa.me/$intl?text=${Uri.encode(message)}")
            val viewIntent = Intent(Intent.ACTION_VIEW, uri)
            try {
                startExternalIntent(context, viewIntent)
                return
            } catch (_: Exception) {
            }
        }
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(pkg)
                putExtra(Intent.EXTRA_TEXT, message)
            }
            try {
                startExternalIntent(context, sendIntent)
                return
            } catch (_: Exception) {
            }
        }
        val chooser = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        prepareStartIntent(context, chooser)
        try {
            val c = Intent.createChooser(
                chooser,
                if (Formatters.isRtl()) "مشاركة عبر واتساب" else "Share via WhatsApp"
            )
            startExternalIntent(context, c)
        } catch (_: Exception) {
        }
    }

    fun openExternalUrl(context: Context, url: String) {
        if (url.isBlank()) return
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized))
        try {
            startExternalIntent(context, intent)
        } catch (_: Exception) {
        }
    }

    fun shareToGoogleDriveOrChooser(context: Context, file: File, title: String): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mimeType = if (file.name.endsWith(".zip", ignoreCase = true)) "application/zip" else MIME_JSON
        val driveIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            setPackage("com.google.android.apps.docs")
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, title)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            startExternalIntent(context, driveIntent)
            true
        } catch (_: Exception) {
            shareFile(context, file, mimeType, title)
        }
    }

    fun openDocumentFile(context: Context, filePath: String, mimeType: String): Boolean {
        val file = File(filePath)
        return openFile(context, file, mimeType)
    }

    suspend fun saveFileToDownloads(
        context: Context,
        sourceFile: File,
        mimeType: String
    ): Uri? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return@withContext null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, sourceFile.name)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AqarPlus")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        return@withContext try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: error("Cannot open MediaStore output stream")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (_: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    suspend fun saveFileToUri(
        context: Context,
        sourceFile: File,
        destUri: Uri
    ): Boolean = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return@withContext false
        return@withContext try {
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: return@withContext false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun syncTaskToGoogleCalendar(
        context: Context,
        title: String,
        description: String,
        startMillis: Long,
        endMillis: Long = startMillis + 3_600_000L,
        allDay: Boolean = false
    ): Boolean {
        val baseIntent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
        }
        val googleCalIntent = Intent(baseIntent).apply {
            setPackage("com.google.android.calendar")
        }
        return try {
            startExternalIntent(context, googleCalIntent)
            true
        } catch (_: Exception) {
            try {
                val chooser = Intent.createChooser(
                    baseIntent,
                    if (Formatters.isRtl()) "مزامنة مع تقويم Google" else "Sync with Google Calendar"
                )
                startExternalIntent(context, chooser)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun loadBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val bytes = com.example.storage.LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(File(path))
            ?: return null
        if (bytes.isEmpty()) return null
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 512) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        }.getOrNull()
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun sanitizeXmlText(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val code = ch.code
            val validXmlChar = code == 0x9 || code == 0xA || code == 0xD ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (validXmlChar) {
                when (ch) {
                    '&' -> sb.append("&amp;")
                    '<' -> sb.append("&lt;")
                    '>' -> sb.append("&gt;")
                    '"' -> sb.append("&quot;")
                    '\'' -> sb.append("&apos;")
                    else -> sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private fun sanitizeSheetName(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/*?\\[\\]:]"), " ").trim()
        return cleaned.take(31).ifBlank { "Sheet" }
    }

    private fun colName(index: Int): String {
        var idx = index
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.insert(0, ('A' + (idx % 26)))
            idx = idx / 26 - 1
        }
        return sb.toString()
    }

    private fun formatXmlDouble(value: Double): String {
        if (!value.isFinite() || value == 0.0) return "0"
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    }

    private fun worksheetXml(rows: List<List<ExcelCell>>, isRtl: Boolean): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView rightToLeft="${if (isRtl) "1" else "0"}" workbookViewId="0"/></sheetViews>""")

        // Compute column widths for clean readability
        val colCount = rows.maxOfOrNull { it.size } ?: 0
        if (colCount > 0) {
            sb.append("<cols>")
            for (c in 0 until colCount) {
                val maxLen = rows.maxOfOrNull { row -> row.getOrNull(c)?.displayLength ?: 0 } ?: 10
                val width = (maxLen + 5).coerceIn(12, 42)
                val colNum = c + 1
                sb.append("""<col min="$colNum" max="$colNum" width="$width" customWidth="1"/>""")
            }
            sb.append("</cols>")
        }

        sb.append("<sheetData>")
        rows.forEachIndexed { rIdx, cols ->
            val rowNum = rIdx + 1
            val htAttr = if (rIdx == 0) """ ht="24" customHeight="1"""" else """ ht="20" customHeight="1""""
            sb.append("""<row r="$rowNum"$htAttr>""")
            cols.forEachIndexed { cIdx, cell ->
                val ref = "${colName(cIdx)}$rowNum"
                val s = cell.styleIndex
                when (cell) {
                    is ExcelCell.Text -> {
                        sb.append("""<c r="$ref" s="$s" t="inlineStr"><is><t xml:space="preserve">${sanitizeXmlText(cell.value)}</t></is></c>""")
                    }
                    is ExcelCell.Number -> {
                        sb.append("""<c r="$ref" s="$s"><v>${formatXmlDouble(cell.value)}</v></c>""")
                    }
                    is ExcelCell.Integer -> {
                        sb.append("""<c r="$ref" s="$s"><v>${String.format(Locale.US, "%d", cell.value)}</v></c>""")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun contentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(sheetNames: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("""<bookViews><workbookView xWindow="0" yWindow="0" windowWidth="20000" windowHeight="12000" activeTab="0"/></bookViews>""")
        append("<sheets>")
        sheetNames.forEachIndexed { idx, name ->
            val id = idx + 1
            append("""<sheet name="${sanitizeXmlText(sanitizeSheetName(name))}" sheetId="$id" r:id="rId$id"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        val stylesId = sheetCount + 1
        append("""<Relationship Id="rId$stylesId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun stylesXml(isRtl: Boolean): String {
        val hAlign = if (isRtl) "right" else "left"
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="2">
    <numFmt numFmtId="164" formatCode="#,##0.00"/>
    <numFmt numFmtId="165" formatCode="#,##0"/>
  </numFmts>
  <fonts count="3">
    <font><sz val="11"/><color rgb="FF0F172A"/><name val="Arial"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
    <font><b/><sz val="11"/><color rgb="FF146342"/><name val="Arial"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF146342"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFECFDF5"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="10">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="164" fontId="2" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$hAlign" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""
    }
}
