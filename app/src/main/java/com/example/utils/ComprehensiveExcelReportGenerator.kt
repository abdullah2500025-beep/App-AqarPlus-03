package com.example.utils

import android.content.Context
import com.example.data.local.CompanySettings
import com.example.data.local.LegalActionEntity
import com.example.data.local.TenantEntity
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptNumberFormatter
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.domain.reports.ReportsAnalyticsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ComprehensiveExcelReportGenerator {

    private const val STYLE_HEADER = 1
    private const val STYLE_BODY = 2
    private const val STYLE_BODY_ALT = 3
    private const val STYLE_NUM = 4
    private const val STYLE_NUM_ALT = 5
    private const val STYLE_INT = 6
    private const val STYLE_INT_ALT = 7
    private const val STYLE_TOTAL_LABEL = 8
    private const val STYLE_TOTAL_NUM = 9

    private sealed interface XlsxCell {
        val styleIndex: Int
        val displayLen: Int

        data class Text(val value: String, override val styleIndex: Int) : XlsxCell {
            override val displayLen: Int get() = value.length
        }

        data class Number(val value: Double, override val styleIndex: Int) : XlsxCell {
            override val displayLen: Int get() = 14
        }

        data class Integer(val value: Int, override val styleIndex: Int) : XlsxCell {
            override val displayLen: Int get() = value.toString().length + 3
        }
    }

    private data class SheetModel(
        val name: String,
        val rows: List<List<XlsxCell>>,
        val enableAutoFilter: Boolean = true
    )

    suspend fun generate(
        context: Context,
        settings: CompanySettings,
        snapshot: ReportsAnalyticsSnapshot,
        sequenceResolution: PaymentSequenceResolution,
        tenants: List<TenantEntity>,
        documentLanguage: DocumentLanguage
    ): File = withContext(Dispatchers.IO) {
        val f = DocumentFormattingContext.forReport(settings, documentLanguage)
        val isRtl = f.isRtl
        val periodDesc = snapshot.filter.describePeriod(f, snapshot.generatedAtMillis)
        val generatedStr = f.formatDateTime(snapshot.generatedAtMillis)
        val tenantsById = tenants.associateBy { it.id }

        val file = ReportExporter.createUniqueReportFile(
            context = context,
            prefix = "AqarPlus_Comprehensive_Workbook",
            suffix = documentLanguage.key,
            ext = "xlsx"
        )

        val k = snapshot.kpis
        val rec = snapshot.reconciliation

        // 1. Overview & KPIs
        val overviewRows = mutableListOf<List<XlsxCell>>(
            listOf(
                XlsxCell.Text(f.label("المؤشر / البند", "Metric / Indicator"), STYLE_HEADER),
                XlsxCell.Text(f.label("القيمة العددية", "Numeric Value"), STYLE_HEADER),
                XlsxCell.Text(f.label("التفاصيل / الملاحظات", "Details / Context"), STYLE_HEADER)
            ),
            rowText(f.label("اسم المنشأة", "Organization"), 0.0, settings.officeName.ifBlank { "Aqar Plus" }, false),
            rowText(f.label("الفترة الزمنية", "Reporting Period"), 0.0, periodDesc, true),
            rowText(f.label("تاريخ الإصدار", "Generated At"), 0.0, generatedStr, false),
            rowNum(f.label("الإيجار المحصل", "Collected Rent"), k.rentCollectedTotal, settings.currencyCode, true),
            rowNum(f.label("إيرادات تشغيلية أخرى (سعي/إلغاء/رسوم)", "Other Operating Revenue"), k.otherOperatingCollectedTotal, settings.currencyCode, false),
            rowNum(f.label("عمولات السعي المحصلة", "Collected Brokerage Fees"), k.brokerageFeesTotal, settings.currencyCode, true),
            rowNum(f.label("رسوم الإلغاء المبكر المحصلة", "Collected Cancellation Fees"), k.cancellationFeesTotal, settings.currencyCode, false),
            rowNum(f.label("رسوم تشغيلية أخرى محصلة", "Collected Other Operating Fees"), k.otherFeesCollectedTotal, settings.currencyCode, true),
            rowNum(f.label("إجمالي النقد المحصل", "Gross Cash Collected"), k.grossCashInflowTotal, settings.currencyCode, true),
            rowNum(f.label("إجمالي الإيرادات التشغيلية المحصلة", "Total Operating Collected Revenue"), k.collectedTotal, settings.currencyCode, false),
            rowNum(f.label("المبالغ المعلقة المؤكدة", "Pending Confirmed Receivables"), k.pendingTotal, settings.currencyCode, true),
            rowNum(f.label("المبالغ المتأخرة المؤكدة", "Overdue Confirmed Receivables"), k.overdueTotal, settings.currencyCode, false),
            rowNum(f.label("التزامات قيد المراجعة (مستبعدة)", "Pending Review Obligations (Excluded)"), k.pendingReviewExpectedTotal, settings.currencyCode, true),
            rowNum(f.label("التأمينات المستردة (مستبعدة من الإيراد)", "Security Deposits (Refundable - Excluded)"), k.securityDepositsCollectedTotal, settings.currencyCode, false),
            rowNum(f.label("الدفعات المقدمة غير المخصصة (مستبعدة)", "Unallocated Advances (Excluded)"), k.advanceCollectedTotal, settings.currencyCode, true),
            rowNum(f.label("تحصيلات غير مخصصة", "Unallocated Collections"), k.unallocatedCollectedTotal, settings.currencyCode, false),
            rowNum(f.label("إجمالي المصاريف والصيانة", "Total Expenses & Maintenance"), k.expensesTotal, settings.currencyCode, true),
            rowNum(f.label("المصاريف المدفوعة فعلياً", "Paid Expenses"), k.paidExpensesTotal, settings.currencyCode, false),
            rowNum(f.label("صافي الدخل التشغيلي الفعلي", "Actual Net Operating Income"), k.netProfit, settings.currencyCode, true, isTotal = true),
            rowNum(f.label("معدل التحصيل (%)", "Collection Rate (%)"), k.collectionRate * 100.0, "${f.formatInt(k.paidPaymentsCount)} / ${f.formatInt(k.paymentsCount)}", false),
            rowNum(f.label("معدل الإشغال (%)", "Occupancy Rate (%)"), k.occupancyRate * 100.0, "${f.formatInt(k.occupiedUnits)} / ${f.formatInt(k.leasableUnits)}", true),
            rowInt(f.label("عدد العقارات", "Total Properties"), k.totalProperties, "", false),
            rowInt(f.label("إجمالي الوحدات", "Total Units"), k.totalUnits, "${f.label("شاغرة", "Vacant")}: ${k.vacantUnits} • ${f.label("صيانة", "Maint")}: ${k.maintenanceUnits}", true),
            rowInt(f.label("العقود النشطة", "Active Contracts"), k.activeContractsCount, "${f.label("قريبة الانتهاء", "Expiring Soon")}: ${k.expiringSoonContractsCount}", false),
            rowNum(
                f.label("تحقق المطابقة المالية (مجموع العقارات مقابل الإجمالي)", "Financial Reconciliation (Properties Sum vs Total)"),
                rec.kpiCollected,
                if (rec.isReconciled) f.label("متطابق 100%", "100% Reconciled") else "${f.label("غير مربوط:", "Unallocated:")} ${rec.unallocatedCollected}",
                true,
                isTotal = true
            )
        )

        // 2. Revenues & Receipts
        val receiptHeaders = listOf(
            f.label("رقم السند", "Receipt #"),
            f.label("رقم القسط", "Installment #"),
            f.label("المستأجر", "Tenant"),
            f.label("العقار", "Property"),
            f.label("الوحدة", "Unit"),
            f.label("الفئة", "Category"),
            f.label("وسيلة الدفع", "Method"),
            f.label("الموظف المُصدر", "Issued By"),
            f.label("المبلغ", "Amount"),
            f.label("تاريخ الاستحقاق", "Due Date"),
            f.label("تاريخ الدفع", "Paid Date"),
            f.label("الحالة", "Status"),
            f.label("ملاحظات", "Notes")
        )
        val normalizedLedger = ReportsAnalyticsEngine.buildNormalizedLedgerRows(
            snapshot = snapshot,
            sequenceResolution = sequenceResolution,
            tenants = tenants
        )
        val receiptRows = mutableListOf<List<XlsxCell>>(receiptHeaders.map { XlsxCell.Text(it, STYLE_HEADER) })
        normalizedLedger.forEachIndexed { idx, row ->
            val st = if (idx % 2 == 0) STYLE_BODY else STYLE_BODY_ALT
            val nt = if (idx % 2 == 0) STYLE_NUM else STYLE_NUM_ALT
            val instCode = row.installmentCode
            val recNo = row.originalPayment?.let { p ->
                ReceiptNumberFormatter.resolveDisplayReceiptNumber(
                    p.receiptNumber, p.id, settings, f, p.paidDateMillis ?: p.dueDateMillis
                )
            } ?: row.receiptNumber
            receiptRows.add(
                listOf(
                    XlsxCell.Text(recNo, st),
                    XlsxCell.Text(if (instCode.isNotBlank()) f.localizeDigits(instCode) else "-", st),
                    XlsxCell.Text(row.tenantName, st),
                    XlsxCell.Text(row.propertyName, st),
                    XlsxCell.Text(row.unitNumber, st),
                    XlsxCell.Text(f.paymentCategoryLabel(row.category), st),
                    XlsxCell.Text(f.paymentMethodLabel(row.paymentMethod), st),
                    XlsxCell.Text(row.issuedByName.ifBlank { "-" }, st),
                    XlsxCell.Number(row.amount, nt),
                    XlsxCell.Text(f.formatDate(row.dueDateMillis), st),
                    XlsxCell.Text(row.paidDateMillis?.let { f.formatDate(it) } ?: "-", st),
                    XlsxCell.Text(f.label(row.statusAr, row.statusEn), st),
                    XlsxCell.Text(row.notes, st)
                )
            )
        }
        if (normalizedLedger.isNotEmpty()) {
            fun addSeparatedReceiptFooter(labelAr: String, labelEn: String, amount: Double) {
                receiptRows.add(
                    listOf(
                        XlsxCell.Text(f.label(labelAr, labelEn), STYLE_TOTAL_LABEL),
                        XlsxCell.Text("", STYLE_TOTAL_LABEL), XlsxCell.Text("", STYLE_TOTAL_LABEL),
                        XlsxCell.Text("", STYLE_TOTAL_LABEL), XlsxCell.Text("", STYLE_TOTAL_LABEL),
                        XlsxCell.Text("", STYLE_TOTAL_LABEL), XlsxCell.Text("", STYLE_TOTAL_LABEL),
                        XlsxCell.Text("", STYLE_TOTAL_LABEL),
                        XlsxCell.Number(amount, STYLE_TOTAL_NUM),
                        XlsxCell.Text("", STYLE_TOTAL_LABEL), XlsxCell.Text("", STYLE_TOTAL_LABEL),
                        XlsxCell.Text("", STYLE_TOTAL_LABEL), XlsxCell.Text("", STYLE_TOTAL_LABEL)
                    )
                )
            }
            addSeparatedReceiptFooter("إجمالي النقد المحصل", "Gross Cash Collected", k.grossCashInflowTotal)
            addSeparatedReceiptFooter("إجمالي الإيراد التشغيلي المحصل (إيجار + رسوم)", "Operating Collected Total (Rent + Fees)", k.collectedTotal)
            addSeparatedReceiptFooter("إجمالي الإيجار المحصل", "Collected Rent Total", k.rentCollectedTotal)
            addSeparatedReceiptFooter("إيرادات تشغيلية أخرى محصلة", "Other Operating Revenue Collected", k.otherOperatingCollectedTotal)
            addSeparatedReceiptFooter("التأمينات المستردة (مستبعدة من الإيراد)", "Security Deposits (Excluded)", k.securityDepositsCollectedTotal)
            addSeparatedReceiptFooter("الدفعات المقدمة غير المخصصة (مستبعدة)", "Unallocated Advances (Excluded)", k.advanceCollectedTotal)
            addSeparatedReceiptFooter("تحصيلات غير مخصصة", "Unallocated Collections", k.unallocatedCollectedTotal)
            addSeparatedReceiptFooter("المستحقات المؤكدة غير المسددة (معلق + متأخر)", "Confirmed Unpaid (Pending + Overdue)", k.expectedTotal)
        }

        // 3. Expenses & Maintenance
        val expHeaders = listOf(
            f.label("البيان", "Title"),
            f.label("الفئة", "Category"),
            f.label("العقار", "Property"),
            f.label("الوحدة", "Unit"),
            f.label("المورد / الفني", "Vendor"),
            f.label("المبلغ", "Amount"),
            f.label("التاريخ", "Date"),
            f.label("الحالة", "Status"),
            f.label("ملاحظات", "Notes")
        )
        val expRows = mutableListOf<List<XlsxCell>>(expHeaders.map { XlsxCell.Text(it, STYLE_HEADER) })
        snapshot.filteredExpenses.forEachIndexed { idx, e ->
            val st = if (idx % 2 == 0) STYLE_BODY else STYLE_BODY_ALT
            val nt = if (idx % 2 == 0) STYLE_NUM else STYLE_NUM_ALT
            expRows.add(
                listOf(
                    XlsxCell.Text(e.title, st),
                    XlsxCell.Text(f.expenseCategoryLabel(e.categoryEnum), st),
                    XlsxCell.Text(e.propertyNameSnapshot, st),
                    XlsxCell.Text(e.unitNumberSnapshot, st),
                    XlsxCell.Text(e.vendorName, st),
                    XlsxCell.Number(e.amount, nt),
                    XlsxCell.Text(f.formatDate(e.dateMillis), st),
                    XlsxCell.Text(f.expenseStatusLabel(e.statusEnum), st),
                    XlsxCell.Text(e.notes, st)
                )
            )
        }
        if (snapshot.filteredExpenses.isNotEmpty()) {
            expRows.add(
                listOf(
                    XlsxCell.Text(f.label("الإجمالي", "Total"), STYLE_TOTAL_LABEL),
                    XlsxCell.Text("", STYLE_TOTAL_LABEL), XlsxCell.Text("", STYLE_TOTAL_LABEL),
                    XlsxCell.Text("", STYLE_TOTAL_LABEL), XlsxCell.Text("", STYLE_TOTAL_LABEL),
                    XlsxCell.Number(k.expensesTotal, STYLE_TOTAL_NUM),
                    XlsxCell.Text("", STYLE_TOTAL_LABEL), XlsxCell.Text("", STYLE_TOTAL_LABEL),
                    XlsxCell.Text("", STYLE_TOTAL_LABEL)
                )
            )
        }

        // 4. Property Performance
        val propHeaders = listOf(
            f.label("العقار", "Property"),
            f.label("الموقع", "Location"),
            f.label("إجمالي الوحدات", "Total Units"),
            f.label("المؤجرة", "Occupied"),
            f.label("الشاغرة", "Vacant"),
            f.label("نسبة الإشغال %", "Occupancy %"),
            f.label("المحصل", "Collected"),
            f.label("المعلق", "Pending"),
            f.label("المتأخر", "Overdue"),
            f.label("المصاريف", "Expenses"),
            f.label("صافي الدخل", "Net Income")
        )
        val propRows = mutableListOf<List<XlsxCell>>(propHeaders.map { XlsxCell.Text(it, STYLE_HEADER) })
        snapshot.propertyPerformances.forEachIndexed { idx, r ->
            val st = if (idx % 2 == 0) STYLE_BODY else STYLE_BODY_ALT
            val nt = if (idx % 2 == 0) STYLE_NUM else STYLE_NUM_ALT
            val it = if (idx % 2 == 0) STYLE_INT else STYLE_INT_ALT
            propRows.add(
                listOf(
                    XlsxCell.Text(r.property.name, st),
                    XlsxCell.Text(r.property.effectiveLocation, st),
                    XlsxCell.Integer(r.totalUnits, it),
                    XlsxCell.Integer(r.occupiedUnits, it),
                    XlsxCell.Integer(r.vacantUnits, it),
                    XlsxCell.Number(r.occupancyRate * 100.0, nt),
                    XlsxCell.Number(r.collectedAmount, nt),
                    XlsxCell.Number(r.pendingAmount, nt),
                    XlsxCell.Number(r.overdueAmount, nt),
                    XlsxCell.Number(r.totalExpensesAmount, nt),
                    XlsxCell.Number(r.netIncome, nt)
                )
            )
        }

        // 5. Unit Performance
        val unitHeaders = listOf(
            f.label("العقار", "Property"),
            f.label("رقم الوحدة", "Unit #"),
            f.label("الدور", "Floor"),
            f.label("الحالة", "Status"),
            f.label("المستأجر الحالي", "Active Tenant"),
            f.label("الإيجار الأساسي", "Base Rent"),
            f.label("المحصل", "Collected"),
            f.label("غير مسدد", "Unpaid"),
            f.label("المصاريف", "Expenses"),
            f.label("صافي الوحدة", "Net Income")
        )
        val unitRows = mutableListOf<List<XlsxCell>>(unitHeaders.map { XlsxCell.Text(it, STYLE_HEADER) })
        snapshot.unitPerformances.forEachIndexed { idx, u ->
            val st = if (idx % 2 == 0) STYLE_BODY else STYLE_BODY_ALT
            val nt = if (idx % 2 == 0) STYLE_NUM else STYLE_NUM_ALT
            unitRows.add(
                listOf(
                    XlsxCell.Text(u.propertyName.ifBlank { "-" }, st),
                    XlsxCell.Text(u.unit.unitNumber, st),
                    XlsxCell.Text(u.unit.floor, st),
                    XlsxCell.Text(f.unitStatusLabel(u.unit.statusEnum), st),
                    XlsxCell.Text(u.activeTenantName.ifBlank { "-" }, st),
                    XlsxCell.Number(u.unit.rentAmount, nt),
                    XlsxCell.Number(u.collectedAmount, nt),
                    XlsxCell.Number(u.pendingOrOverdueAmount, nt),
                    XlsxCell.Number(u.expensesAmount, nt),
                    XlsxCell.Number(u.netIncome, nt)
                )
            )
        }

        // 6. Tenant Balances & Contracts
        val tenantHeaders = listOf(
            f.label("المستأجر", "Tenant"),
            f.label("الجوال", "Phone"),
            f.label("العقار", "Property"),
            f.label("الوحدات", "Units"),
            f.label("دورة الدفع", "Cycle"),
            f.label("الإيجار", "Contract Rent"),
            f.label("الأقساط المدفوعة", "Paid Inst."),
            f.label("إجمالي الأقساط", "Total Inst."),
            f.label("المحصل", "Collected"),
            f.label("المعلق", "Pending"),
            f.label("المتأخر", "Overdue"),
            f.label("بداية العقد", "Lease Start"),
            f.label("نهاية العقد", "Lease End"),
            f.label("الحالة", "Status")
        )
        val tenantRows = mutableListOf<List<XlsxCell>>(tenantHeaders.map { XlsxCell.Text(it, STYLE_HEADER) })
        snapshot.tenantBalances.forEachIndexed { idx, tb ->
            val st = if (idx % 2 == 0) STYLE_BODY else STYLE_BODY_ALT
            val nt = if (idx % 2 == 0) STYLE_NUM else STYLE_NUM_ALT
            val it = if (idx % 2 == 0) STYLE_INT else STYLE_INT_ALT
            tenantRows.add(
                listOf(
                    XlsxCell.Text(tb.tenant.fullName, st),
                    XlsxCell.Text(tb.tenant.primaryPhone, st),
                    XlsxCell.Text(tb.propertyName.ifBlank { "-" }, st),
                    XlsxCell.Text(tb.unitLabel.ifBlank { "-" }, st),
                    XlsxCell.Text(f.paymentCycleLabel(tb.tenant.cycleEnum), st),
                    XlsxCell.Number(tb.tenant.rentAmount, nt),
                    XlsxCell.Integer(tb.paidInstallmentsCount, it),
                    XlsxCell.Integer(tb.totalInstallmentsCount, it),
                    XlsxCell.Number(tb.totalCollected, nt),
                    XlsxCell.Number(tb.totalPending, nt),
                    XlsxCell.Number(tb.totalOverdue, nt),
                    XlsxCell.Text(f.formatDate(tb.tenant.leaseStartMillis), st),
                    XlsxCell.Text(f.formatDate(tb.tenant.leaseEndMillis), st),
                    XlsxCell.Text(if (tb.tenant.isActive) f.label("نشط", "Active") else f.label("مؤرشف", "Archived"), st)
                )
            )
        }

        // 7. Installment Plan Tracking
        val planHeaders = listOf(
            f.label("رقم الخطة", "Plan Seq #"),
            f.label("المستأجر", "Tenant"),
            f.label("العقار", "Property"),
            f.label("الوحدة", "Unit"),
            f.label("إجمالي الأقساط", "Total Inst."),
            f.label("مدفوع بالكامل", "Paid"),
            f.label("مدفوع جزئياً", "Partial"),
            f.label("متأخر", "Overdue"),
            f.label("مجدول", "Scheduled"),
            f.label("المتوقع", "Expected Total"),
            f.label("المحصل", "Collected Total"),
            f.label("المتبقي", "Remaining Total"),
            f.label("نسبة الإنجاز %", "Completion %")
        )
        val planRows = mutableListOf<List<XlsxCell>>(planHeaders.map { XlsxCell.Text(it, STYLE_HEADER) })
        snapshot.installmentPlans.forEachIndexed { idx, pl ->
            val st = if (idx % 2 == 0) STYLE_BODY else STYLE_BODY_ALT
            val nt = if (idx % 2 == 0) STYLE_NUM else STYLE_NUM_ALT
            val it = if (idx % 2 == 0) STYLE_INT else STYLE_INT_ALT
            planRows.add(
                listOf(
                    XlsxCell.Integer(if (pl.schedule.planSequence > 0) pl.schedule.planSequence else pl.schedule.id.toInt(), it),
                    XlsxCell.Text(pl.tenantName.ifBlank { "-" }, st),
                    XlsxCell.Text(pl.propertyName.ifBlank { "-" }, st),
                    XlsxCell.Text(pl.unitNumber.ifBlank { "-" }, st),
                    XlsxCell.Integer(pl.totalInstallments, it),
                    XlsxCell.Integer(pl.paidCount, it),
                    XlsxCell.Integer(pl.partialCount, it),
                    XlsxCell.Integer(pl.overdueCount, it),
                    XlsxCell.Integer(pl.scheduledOrDueTodayCount, it),
                    XlsxCell.Number(pl.expectedTotal, nt),
                    XlsxCell.Number(pl.collectedTotal, nt),
                    XlsxCell.Number(pl.remainingTotal, nt),
                    XlsxCell.Number(pl.completionRatio * 100.0, nt)
                )
            )
        }

        // 8. Monthly & Annual Summaries
        val summaryHeaders = listOf(
            f.label("النوع", "Granularity"),
            f.label("الفترة", "Period"),
            f.label("السندات", "Receipts"),
            f.label("المصاريف (عدد)", "Expenses Cnt"),
            f.label("المحصل", "Collected"),
            f.label("غير مسدد", "Pending & Overdue"),
            f.label("إجمالي المصاريف", "Total Expenses"),
            f.label("المصاريف المدفوعة", "Paid Expenses"),
            f.label("صافي التدفق", "Net Cashflow")
        )
        val summaryRows = mutableListOf<List<XlsxCell>>(summaryHeaders.map { XlsxCell.Text(it, STYLE_HEADER) })
        snapshot.monthlySeries.forEachIndexed { idx, pt ->
            val st = if (idx % 2 == 0) STYLE_BODY else STYLE_BODY_ALT
            val nt = if (idx % 2 == 0) STYLE_NUM else STYLE_NUM_ALT
            val it = if (idx % 2 == 0) STYLE_INT else STYLE_INT_ALT
            val periodName = "${ReportPeriodFilter.monthDisplayName(pt.monthOneBased, documentLanguage)} ${f.formatInt(pt.year)}"
            summaryRows.add(
                listOf(
                    XlsxCell.Text(f.label("شهري", "Monthly"), st),
                    XlsxCell.Text(periodName, st),
                    XlsxCell.Integer(pt.receiptsCount, it),
                    XlsxCell.Integer(pt.expensesCount, it),
                    XlsxCell.Number(pt.collectedAmount, nt),
                    XlsxCell.Number(pt.pendingAndOverdueAmount, nt),
                    XlsxCell.Number(pt.expensesAmount, nt),
                    XlsxCell.Number(pt.paidExpensesAmount, nt),
                    XlsxCell.Number(pt.netAmount, nt)
                )
            )
        }
        snapshot.annualSeries.forEach { yr ->
            summaryRows.add(
                listOf(
                    XlsxCell.Text(f.label("سنوي", "Annual"), STYLE_TOTAL_LABEL),
                    XlsxCell.Text(f.formatInt(yr.year), STYLE_TOTAL_LABEL),
                    XlsxCell.Integer(yr.receiptsCount, STYLE_TOTAL_LABEL),
                    XlsxCell.Integer(yr.expensesCount, STYLE_TOTAL_LABEL),
                    XlsxCell.Number(yr.collectedAmount, STYLE_TOTAL_NUM),
                    XlsxCell.Number(yr.pendingAndOverdueAmount, STYLE_TOTAL_NUM),
                    XlsxCell.Number(yr.expensesAmount, STYLE_TOTAL_NUM),
                    XlsxCell.Number(yr.paidExpensesAmount, STYLE_TOTAL_NUM),
                    XlsxCell.Number(yr.netAmount, STYLE_TOTAL_NUM)
                )
            )
        }

        // 9. Legal Actions (Reference Only)
        val legalHeaders = listOf(
            f.label("المستأجر", "Tenant"),
            f.label("العقار", "Property"),
            f.label("الوحدة", "Unit"),
            f.label("نوع الإجراء", "Procedure Type"),
            f.label("رقم القضية / الطلب", "Case / Request #"),
            f.label("الجهة", "Authority"),
            f.label("المبلغ المطالب به (مرجعي)", "Claimed Amount (Ref)"),
            f.label("التاريخ", "Action Date"),
            f.label("الحالة", "Status"),
            f.label("ملاحظات", "Notes")
        )
        val legalRows = mutableListOf<List<XlsxCell>>(legalHeaders.map { XlsxCell.Text(it, STYLE_HEADER) })
        snapshot.filteredLegalActions.forEachIndexed { idx, la: LegalActionEntity ->
            val st = if (idx % 2 == 0) STYLE_BODY else STYLE_BODY_ALT
            val nt = if (idx % 2 == 0) STYLE_NUM else STYLE_NUM_ALT
            legalRows.add(
                listOf(
                    XlsxCell.Text(tenantsById[la.tenantId]?.fullName ?: "-", st),
                    XlsxCell.Text(la.propertyNameSnapshot.ifBlank { "-" }, st),
                    XlsxCell.Text(la.unitNumberSnapshot.ifBlank { "-" }, st),
                    XlsxCell.Text(f.legalActionTypeLabel(la.actionTypeEnum), st),
                    XlsxCell.Text(la.caseOrRequestNumber.ifBlank { "-" }, st),
                    XlsxCell.Text(la.authorityName.ifBlank { "-" }, st),
                    XlsxCell.Number(la.claimedAmount, nt),
                    XlsxCell.Text(f.formatDate(la.actionDateMillis), st),
                    XlsxCell.Text(f.legalActionStatusLabel(la.statusEnum), st),
                    XlsxCell.Text(la.notes, st)
                )
            )
        }

        val sheets = listOf(
            SheetModel(sheetTabName(documentLanguage, "نظرة عامة", "Overview"), overviewRows, enableAutoFilter = false),
            SheetModel(sheetTabName(documentLanguage, "الإيرادات والسندات", "Revenues & Receipts"), receiptRows),
            SheetModel(sheetTabName(documentLanguage, "المصاريف والصيانة", "Expenses"), expRows),
            SheetModel(sheetTabName(documentLanguage, "أداء العقارات", "Property Perf"), propRows),
            SheetModel(sheetTabName(documentLanguage, "أداء الوحدات", "Unit Perf"), unitRows),
            SheetModel(sheetTabName(documentLanguage, "أرصدة المستأجرين", "Tenant Balances"), tenantRows),
            SheetModel(sheetTabName(documentLanguage, "خطط الأقساط", "Installment Plans"), planRows),
            SheetModel(sheetTabName(documentLanguage, "الملخص الشهري والسنوي", "Monthly & Annual"), summaryRows),
            SheetModel(sheetTabName(documentLanguage, "الإجراءات القانونية", "Legal Actions"), legalRows)
        )

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml(sheets.size))
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml(sheets.map { it.name }))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml(sheets.size))
            writeZipEntry(zip, "xl/styles.xml", stylesXml(isRtl))
            sheets.forEachIndexed { idx, sheet ->
                writeZipEntry(
                    zip,
                    "xl/worksheets/sheet${idx + 1}.xml",
                    worksheetXml(sheet.rows, isRtl, sheet.enableAutoFilter)
                )
            }
        }
        file
    }

    private fun sheetTabName(docLang: DocumentLanguage, ar: String, en: String): String {
        val raw = when (docLang) {
            DocumentLanguage.ARABIC -> ar
            DocumentLanguage.ENGLISH -> en
            DocumentLanguage.BILINGUAL -> "$ar - $en"
        }
        return raw.replace(Regex("[\\\\/*?\\[\\]:]"), " ").trim().take(31).ifBlank { "Sheet" }
    }

    private fun rowText(label: String, numericPlaceholder: Double, detail: String, alt: Boolean): List<XlsxCell> {
        val st = if (alt) STYLE_BODY_ALT else STYLE_BODY
        val nt = if (alt) STYLE_NUM_ALT else STYLE_NUM
        return listOf(XlsxCell.Text(label, st), XlsxCell.Number(numericPlaceholder, nt), XlsxCell.Text(detail, st))
    }

    private fun rowNum(label: String, value: Double, detail: String, alt: Boolean, isTotal: Boolean = false): List<XlsxCell> {
        val st = when {
            isTotal -> STYLE_TOTAL_LABEL
            alt -> STYLE_BODY_ALT
            else -> STYLE_BODY
        }
        val nt = when {
            isTotal -> STYLE_TOTAL_NUM
            alt -> STYLE_NUM_ALT
            else -> STYLE_NUM
        }
        return listOf(XlsxCell.Text(label, st), XlsxCell.Number(value, nt), XlsxCell.Text(detail, st))
    }

    private fun rowInt(label: String, value: Int, detail: String, alt: Boolean): List<XlsxCell> {
        val st = if (alt) STYLE_BODY_ALT else STYLE_BODY
        val it = if (alt) STYLE_INT_ALT else STYLE_INT
        return listOf(XlsxCell.Text(label, st), XlsxCell.Integer(value, it), XlsxCell.Text(detail, st))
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
            val valid = code == 0x9 || code == 0xA || code == 0xD ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (valid) {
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

    private fun worksheetXml(rows: List<List<XlsxCell>>, isRtl: Boolean, enableAutoFilter: Boolean): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView rightToLeft="${if (isRtl) "1" else "0"}" workbookViewId="0"/></sheetViews>""")

        val colCount = rows.maxOfOrNull { it.size } ?: 0
        if (colCount > 0) {
            sb.append("<cols>")
            for (c in 0 until colCount) {
                val maxLen = rows.maxOfOrNull { row -> row.getOrNull(c)?.displayLen ?: 0 } ?: 10
                val width = (maxLen + 5).coerceIn(12, 44)
                val colNum = c + 1
                sb.append("""<col min="$colNum" max="$colNum" width="$width" customWidth="1"/>""")
            }
            sb.append("</cols>")
        }

        sb.append("<sheetData>")
        rows.forEachIndexed { rIdx, cols ->
            val rowNum = rIdx + 1
            val htAttr = if (rIdx == 0) """ ht="25" customHeight="1"""" else """ ht="20" customHeight="1""""
            sb.append("""<row r="$rowNum"$htAttr>""")
            cols.forEachIndexed { cIdx, cell ->
                val ref = "${colName(cIdx)}$rowNum"
                val s = cell.styleIndex
                when (cell) {
                    is XlsxCell.Text -> sb.append("""<c r="$ref" s="$s" t="inlineStr"><is><t xml:space="preserve">${sanitizeXmlText(cell.value)}</t></is></c>""")
                    is XlsxCell.Number -> sb.append("""<c r="$ref" s="$s"><v>${formatXmlDouble(cell.value)}</v></c>""")
                    is XlsxCell.Integer -> sb.append("""<c r="$ref" s="$s"><v>${String.format(Locale.US, "%d", cell.value)}</v></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        if (enableAutoFilter && colCount > 0 && rows.size > 1) {
            sb.append("""<autoFilter ref="A1:${colName(colCount - 1)}${rows.size}"/>""")
        }
        sb.append("</worksheet>")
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
            append("""<sheet name="${sanitizeXmlText(name)}" sheetId="$id" r:id="rId$id"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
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
    <font><b/><sz val="11"/><color rgb="FF065F46"/><name val="Arial"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF065F46"/></patternFill></fill>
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
