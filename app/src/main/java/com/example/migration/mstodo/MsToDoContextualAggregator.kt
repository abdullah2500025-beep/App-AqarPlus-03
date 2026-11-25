package com.example.migration.mstodo

import com.example.data.local.LeadAndTenantDedupHelper
import com.example.data.local.PaymentCycle
import com.example.data.local.UnitPersonRole
import com.example.utils.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * محرك التجميع والتحليل السياقي لبيانات Microsoft To Do (المرحلة الثالثة).
 *
 * ينفذ الترتيب الإلزامي للتحليل:
 * 1. تحليل اسم القائمة
 * 2. تحديد العقار المحتمل والوحدة
 * 3. تحليل جميع المهام التابعة للقائمة
 * 4. تحليل الملاحظات والنصوص
 * 5. تحليل النص المستخرج من المرفقات (مع حفظ مصدر كل معلومة)
 * 6. ربط البيانات حسب الأدلة
 * 7. إعداد معاينة موحدة قبل الحفظ + تدقيق عدد المهام (ActiveTasksCountAudit)
 * 8. عزل البيانات الغامضة أو المتعارضة تحت «بيانات تحتاج مراجعة»
 */
object MsToDoContextualAggregator {

    private val singleUnitListPrefixRegex = Regex(
        """^\s*(شقة|شقه|وحدة|وحده|فيلا|محل|مكتب|غرفة|غرفه|apt|apartment|unit|villa|shop|office)\s*(?:رقم|no\.?|#)?\s*(\d{1,5})\s*(?:[-–—:/|]\s*|\s+(?:في|بـ?|ب|حي|in|at)\s+|\s+)?(.*)$""",
        RegexOption.IGNORE_CASE
    )

    private val buildingOrMultiUnitKeywords = listOf(
        "عماره", "عمارات", "مبني", "مباني", "مجمع", "برج", "ابراج", "بلازا", "سوق",
        "شقق", "فلل", "وحدات", "محلات", "مكاتب",
        "building", "buildings", "complex", "tower", "compound", "plaza", "mall", "apartments", "villas"
    )

    private val cancelledTaskRegex = Regex(
        """(?:^|[\s\-:،])(?:ملغي|ملغى|ملغاة|ملغيه|مُلغى|مُلغاة|تم\s*إلغاء\s*المهمة|تم\s*الغاء\s*المهمه|ألغيت|الغيت|canceled|cancelled)(?:$|[\s\-:،])""",
        RegexOption.IGNORE_CASE
    )
    private val cancellationFeeGuardRegex = Regex(
        """(?:رسوم\s*(?:ال)?[إا]لغاء|رسوم\s*(?:ال)?فسخ|غرامة\s*(?:ال)?(?:[إا]لغاء|فسخ)|شرط\s*جزائي|إلغاء\s*مبكر|cancellation\s*fee|early\s*cancellation)""",
        RegexOption.IGNORE_CASE
    )

    private val positivePaymentProofRegex = Regex(
        """(?<!غير\s)(?<!لم\s)(?<!لم\sيتم\s)(?:تم\s*السداد|تم\s*الدفع|تم\s*التحصيل|تم\s*التحويل|تم\s*الاستلام|مدفوع|مدفوعة|مدفوعه|مسدد|مسددة|مسدده|مستلم|مستلمة|paid\s*in\s*full|payment\s*received|settled|\bpaid\b)""",
        RegexOption.IGNORE_CASE
    )
    private val negativePaymentRegex = Regex(
        """(?:غير\s*مسدد|غير\s*مدفوع|غير\s*مستلم|لم\s*يُسدد|لم\s*يسدد|لم\s*يُدفع|لم\s*يدفع|لم\s*يتم\s*السداد|لم\s*تُسدد|متأخر|معلق|متبقي|unpaid|not\s*paid|unsettled|overdue|pending)""",
        RegexOption.IGNORE_CASE
    )

    private val formerTenantRegex = Regex(
        """(?:المستأجر\s*السابق|مستأجر\s*سابق|ساكن\s*سابق|سابقاً|سابقا|السابق\s*:|غادر\s*الوحدة|غادر|تم\s*الإخلاء|تم\s*الاخلاء|انتهى\s*عقده|انتهى\s*العقد\s*السابق|former\s*tenant|previous\s*tenant|past\s*tenant|moved\s*out|vacated)""",
        RegexOption.IGNORE_CASE
    )
    private val currentTenantRegex = Regex(
        """(?:المستأجر\s*الحالي|مستأجر\s*حالي|ساكن\s*حالي|الحالي\s*:|عقد\s*ساري|current\s*tenant|active\s*tenant|present\s*tenant)""",
        RegexOption.IGNORE_CASE
    )

    private val confirmedEvictionRegex = Regex(
        """(?:تم\s*الإخلاء|تم\s*الاخلاء|أُخليت|اخليت\s*الوحدة|تم\s*تسليم\s*(?:المفاتيح|المفتاح|الشقة|الوحدة)|مخلاة|eviction\s*completed|handover\s*completed|keys\s*returned|unit\s*vacated)""",
        RegexOption.IGNORE_CASE
    )

    private val elecAccountRegex = Regex(
        """(?:رقم\s*)?حساب\s*(?:ال)?كهرباء[\s:\-|]+([A-Za-z0-9\-]{4,24})|(?:electricity|electric|sec)\s*account\s*(?:no\.?|number|#)?[\s:\-|]+([A-Za-z0-9\-]{4,24})""",
        RegexOption.IGNORE_CASE
    )
    private val elecMeterRegex = Regex(
        """(?:رقم\s*)?عداد\s*(?:ال)?كهرباء[\s:\-|]+([A-Za-z0-9\-]{4,24})|(?:electricity|electric)\s*meter\s*(?:no\.?|number|#)?[\s:\-|]+([A-Za-z0-9\-]{4,24})""",
        RegexOption.IGNORE_CASE
    )
    private val waterAccountRegex = Regex(
        """(?:رقم\s*)?حساب\s*(?:ال)?(?:مياه|ماء)[\s:\-|]+([A-Za-z0-9\-]{4,24})|(?:water|nwc)\s*account\s*(?:no\.?|number|#)?[\s:\-|]+([A-Za-z0-9\-]{4,24})""",
        RegexOption.IGNORE_CASE
    )
    private val waterMeterRegex = Regex(
        """(?:رقم\s*)?عداد\s*(?:ال)?(?:مياه|ماء)[\s:\-|]+([A-Za-z0-9\-]{4,24})|water\s*meter\s*(?:no\.?|number|#)?[\s:\-|]+([A-Za-z0-9\-]{4,24})""",
        RegexOption.IGNORE_CASE
    )
    private val subscriberNumberRegex = Regex(
        """(?:رقم\s*(?:ال)?مشترك|اشتراك\s*رقم|subscriber\s*(?:no\.?|number|#)|subscription\s*(?:no\.?|number|#))[\s:\-|]+([A-Za-z0-9\-]{4,24})""",
        RegexOption.IGNORE_CASE
    )

    private val securityDepositRegex = Regex(
        """(?:مبلغ\s*(?:ال)?تأمين|(?:ال)?تأمين\s*المسترد|تأمين\s*مسترد|(?:ال)?تأمين|(?:ال)?تامين|security\s*deposit|deposit)[\s:\-|]+(\d{1,3}(?:,\d{3})+(?:[.,]\d{1,2})?|\d{2,7}(?:[.,]\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val brokerageRegex = Regex(
        """(?:عمولة\s*(?:ال)?سعي|عمولة\s*وساطة|(?:ال)?سعي|(?:ال)?وساطة|brokerage(?:\s*fee)?|commission)[\s:\-|]+(\d{1,3}(?:,\d{3})+(?:[.,]\d{1,2})?|\d{2,7}(?:[.,]\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val earlyCancellationRegex = Regex(
        """(?:رسوم\s*(?:ال)?[إا]لغاء(?:\s*(?:ال)?مبكر)?|رسوم\s*(?:ال)?فسخ(?:\s*(?:ال)?مبكر)?|غرامة\s*(?:ال)?(?:[إا]لغاء|فسخ)|شرط\s*جزائي|early\s*cancellation(?:\s*fee)?|cancellation\s*fee|termination\s*penalty)[\s:\-|]+(\d{1,3}(?:,\d{3})+(?:[.,]\d{1,2})?|\d{2,7}(?:[.,]\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val debtArrearsRegex = Regex(
        """(?:(?:ال)?مديونية|(?:ال)?متأخرات|ذمة\s*مالية|مستحقات\s*سابقة|رصيد\s*متبقي|متبقي\s*عليه|arrears|debt|outstanding\s*balance)[\s:\-|]+(\d{1,3}(?:,\d{3})+(?:[.,]\d{1,2})?|\d{2,7}(?:[.,]\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val paymentMethodTermsRegex = Regex(
        """(?:طريقة\s*الدفع|وسيلة\s*الدفع|شروط\s*الدفع|آلية\s*السداد|الدفع\s*(?:كل|عبر|عن\s*طريق)|payment\s*method|payment\s*terms)[\s:\-|]+([^\n]+)""",
        RegexOption.IGNORE_CASE
    )

    private val contractStartRegex = Regex(
        """(?:بداية\s*العقد|تاريخ\s*بداية\s*العقد|تاريخ\s*البدء|contract\s*start(?:\s*date)?|lease\s*start)[\s:\-|]+(\d{4}[/\-]\d{1,2}[/\-]\d{1,2}|\d{1,2}[/\-]\d{1,2}[/\-]\d{4})""",
        RegexOption.IGNORE_CASE
    )
    private val contractEndRegex = Regex(
        """(?:نهاية\s*العقد|تاريخ\s*نهاية\s*العقد|انتهاء\s*العقد|contract\s*end(?:\s*date)?|lease\s*end)[\s:\-|]+(\d{4}[/\-]\d{1,2}[/\-]\d{1,2}|\d{1,2}[/\-]\d{1,2}[/\-]\d{4})""",
        RegexOption.IGNORE_CASE
    )

    private val genericMeterWithoutTypeRegex = Regex(
        """(?:رقم\s*)?عداد\s*[:\-]?\s*([A-Za-z0-9\-]{4,24})""",
        RegexOption.IGNORE_CASE
    )

    private val isolatedNumericLineRegex = Regex("""^\s*\d{4,12}\s*$""")

    fun startOfTodayMillis(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /**
     * الخطوتان 1 و2: تحليل اسم القائمة لاستخراج العقار والوحدة الموروثة (إن كانت القائمة مخصصة لوحدة واحدة).
     */
    fun analyzeListName(
        rawListName: String,
        listClassification: MsListClassification,
        tasks: List<MsTodoTask> = emptyList()
    ): ContextualInferenceMetadata {
        val trimmed = Formatters.toLatinDigits(rawListName).trim()
        if (trimmed.isBlank()) {
            return ContextualInferenceMetadata(
                rawListName = rawListName,
                parsedPropertyName = "قائمة بدون عنوان",
                confidence = 0.2,
                inferenceSource = "EMPTY_LIST_NAME",
                inferredAtStep = 1
            )
        }
        val norm = LeadAndTenantDedupHelper.normalizeArabicComparable(trimmed)
        val isMultiUnitBuilding = listClassification == MsListClassification.BUILDING ||
            buildingOrMultiUnitKeywords.any { norm.contains(LeadAndTenantDedupHelper.normalizeArabicComparable(it)) }

        if (isMultiUnitBuilding || !listClassification.createsPropertyRecord) {
            return ContextualInferenceMetadata(
                rawListName = rawListName,
                parsedPropertyName = trimmed,
                parsedUnitName = "",
                isSingleUnitList = false,
                isMultiUnitBuildingList = isMultiUnitBuilding,
                confidence = if (listClassification.createsPropertyRecord) 0.9 else 0.75,
                inferenceSource = "MULTI_UNIT_OR_NON_PROPERTY_LIST",
                inferredAtStep = 1
            )
        }

        val match = singleUnitListPrefixRegex.find(trimmed)
        if (match != null) {
            val rawPrefix = match.groupValues[1].lowercase()
            val num = match.groupValues[2].trim()
            val remainder = match.groupValues[3]
                .replace(Regex("""^[\s\-–—:/|،]+"""), "")
                .trim()
            val normalizedUnit = "${normalizeUnitPrefix(rawPrefix)} $num"

            // If tasks explicitly mention OTHER units, verify whether this is really single-unit
            val explicitUnitsInTasks = tasks.flatMap { task ->
                MicrosoftToDoParser.extractUnitNumbers(
                    Formatters.toLatinDigits(task.title),
                    Formatters.toLatinDigits(task.bodyContent)
                )
            }.distinctBy { MicrosoftToDoParser.normalizeUnitComparable(it) }

            val normParsedUnit = MicrosoftToDoParser.normalizeUnitComparable(normalizedUnit)
            val hasConflictingUnitsInTasks = explicitUnitsInTasks.any {
                MicrosoftToDoParser.normalizeUnitComparable(it) != normParsedUnit
            }

            val resolvedPropertyName = if (remainder.isNotBlank()) remainder else trimmed
            return ContextualInferenceMetadata(
                rawListName = rawListName,
                parsedPropertyName = resolvedPropertyName,
                parsedUnitName = normalizedUnit,
                isSingleUnitList = remainder.isNotBlank() || !hasConflictingUnitsInTasks,
                isMultiUnitBuildingList = false,
                confidence = when {
                    remainder.isNotBlank() && !hasConflictingUnitsInTasks -> 0.94
                    remainder.isNotBlank() -> 0.72
                    else -> 0.6
                },
                inferenceSource = if (remainder.isNotBlank()) "LIST_NAME_UNIT_AND_PROPERTY" else "LIST_NAME_UNIT_ONLY",
                inferredAtStep = 1
            )
        }

        return ContextualInferenceMetadata(
            rawListName = rawListName,
            parsedPropertyName = trimmed,
            parsedUnitName = "",
            isSingleUnitList = false,
            isMultiUnitBuildingList = false,
            confidence = 0.85,
            inferenceSource = "LIST_NAME_PROPERTY_ONLY",
            inferredAtStep = 1
        )
    }

    private fun normalizeUnitPrefix(rawPrefix: String): String = when {
        rawPrefix.contains("فيلا") || rawPrefix.contains("villa") -> "فيلا"
        rawPrefix.contains("محل") || rawPrefix.contains("shop") -> "محل"
        rawPrefix.contains("مكتب") || rawPrefix.contains("office") -> "مكتب"
        rawPrefix.contains("غرف") -> "غرفة"
        rawPrefix.contains("وحد") || rawPrefix.contains("unit") -> "وحدة"
        else -> "شقة"
    }

    fun resolveTaskLifecycleState(
        task: MsTodoTask,
        seenTaskSignatures: MutableSet<String>
    ): TaskLifecycleState {
        val combined = Formatters.toLatinDigits("${task.title}\n${task.bodyContent}")
        if (cancelledTaskRegex.containsMatchIn(combined) && !cancellationFeeGuardRegex.containsMatchIn(combined)) {
            return TaskLifecycleState.CANCELLED
        }
        val normTitle = LeadAndTenantDedupHelper.normalizeArabicComparable(Formatters.toLatinDigits(task.title))
        val normBody = LeadAndTenantDedupHelper.normalizeArabicComparable(Formatters.toLatinDigits(task.bodyContent))
        val signature = "${task.listId}|$normTitle|$normBody|${task.dueDateIso.take(10)}|${task.status.lowercase()}"
        if (normTitle.isNotBlank() && !seenTaskSignatures.add(signature)) {
            return TaskLifecycleState.DUPLICATE
        }
        return TaskLifecycleState.ACTIVE
    }

    fun classifyTaskTemporalStatus(
        isCompleted: Boolean,
        dueDateIso: String,
        dueDateMillis: Long?,
        isExplicitlyOverdue: Boolean,
        referenceTodayMillis: Long = startOfTodayMillis()
    ): TaskTemporalStatus {
        val hasDue = dueDateIso.isNotBlank() || dueDateMillis != null
        return when {
            isCompleted && hasDue -> TaskTemporalStatus.COMPLETED_WITH_DUE_DATE
            isCompleted && !hasDue -> TaskTemporalStatus.COMPLETED_GENERAL
            !isCompleted && (isExplicitlyOverdue || (dueDateMillis != null && dueDateMillis < referenceTodayMillis)) ->
                TaskTemporalStatus.OVERDUE_UNPAID
            !isCompleted && hasDue -> TaskTemporalStatus.UPCOMING
            else -> TaskTemporalStatus.OPEN_NOTE_OR_FOLLOWUP
        }
    }

    fun analyzeRecurrenceCycle(
        task: MsTodoTask,
        unitLabel: String,
        lifecycleState: TaskLifecycleState,
        temporalStatus: TaskTemporalStatus,
        hasExplicitPaymentProof: Boolean,
        siblingOccurrences: List<MsTodoTask> = listOf(task),
        referenceTodayMillis: Long = startOfTodayMillis()
    ): RecurrenceCycleAnalysis? {
        val hasPattern = task.recurrencePatternType.isNotBlank() ||
            task.recurrenceRangeType.isNotBlank() ||
            task.recurrenceStartDate.isNotBlank() ||
            task.recurrenceEndDate.isNotBlank() ||
            task.recurrenceNumberOfOccurrences != null
        if (!hasPattern) return null

        val startIso = task.recurrenceStartDate.ifBlank { task.dueDateIso.take(10) }
        val endIso = task.recurrenceEndDate
        val expectedCount = computeExpectedOccurrences(
            patternType = task.recurrencePatternType,
            interval = task.recurrenceInterval.coerceAtLeast(1),
            startDateIso = startIso,
            endDateIso = endIso,
            explicitOccurrences = task.recurrenceNumberOfOccurrences
        )

        var completedWithProof = 0
        var completedWithoutProof = 0
        var overdueUnpaid = 0
        var upcoming = 0
        var excludedCount = 0

        if (siblingOccurrences.size <= 1) {
            if (lifecycleState != TaskLifecycleState.ACTIVE) {
                excludedCount = 1
            } else {
                when (temporalStatus) {
                    TaskTemporalStatus.COMPLETED_WITH_DUE_DATE, TaskTemporalStatus.COMPLETED_GENERAL -> {
                        if (hasExplicitPaymentProof) completedWithProof++ else completedWithoutProof++
                    }
                    TaskTemporalStatus.OVERDUE_UNPAID -> overdueUnpaid++
                    TaskTemporalStatus.UPCOMING -> upcoming++
                    TaskTemporalStatus.OPEN_NOTE_OR_FOLLOWUP -> Unit
                }
            }
        } else {
            val seenSib = mutableSetOf<String>()
            for (occ in siblingOccurrences) {
                val occLifecycle = resolveTaskLifecycleState(occ, seenSib)
                if (occLifecycle != TaskLifecycleState.ACTIVE) {
                    excludedCount++
                    continue
                }
                val occDueMillis = parseIsoDateMillis(occ.dueDateIso)
                val occText = Formatters.toLatinDigits("${occ.title}\n${occ.bodyContent}")
                val occProof = hasPositivePaymentProof(occText)
                val occOverdue = occ.bodyContent.contains("متأخر") || occ.title.contains("متأخر")
                val occStatus = classifyTaskTemporalStatus(
                    isCompleted = occ.status.equals("completed", ignoreCase = true),
                    dueDateIso = occ.dueDateIso,
                    dueDateMillis = occDueMillis,
                    isExplicitlyOverdue = occOverdue,
                    referenceTodayMillis = referenceTodayMillis
                )
                when (occStatus) {
                    TaskTemporalStatus.COMPLETED_WITH_DUE_DATE, TaskTemporalStatus.COMPLETED_GENERAL -> {
                        if (occProof) completedWithProof++ else completedWithoutProof++
                    }
                    TaskTemporalStatus.OVERDUE_UNPAID -> overdueUnpaid++
                    TaskTemporalStatus.UPCOMING -> upcoming++
                    TaskTemporalStatus.OPEN_NOTE_OR_FOLLOWUP -> Unit
                }
            }
        }

        val intervalLabelAr = when {
            task.recurrencePatternType.contains("month", ignoreCase = true) && task.recurrenceInterval == 3 -> "كل 3 أشهر"
            task.recurrencePatternType.contains("month", ignoreCase = true) && task.recurrenceInterval == 6 -> "كل 6 أشهر"
            task.recurrencePatternType.contains("month", ignoreCase = true) && task.recurrenceInterval > 1 -> "كل ${task.recurrenceInterval} أشهر"
            task.recurrencePatternType.contains("month", ignoreCase = true) -> "شهري"
            task.recurrencePatternType.contains("year", ignoreCase = true) -> "سنوي"
            task.recurrencePatternType.contains("week", ignoreCase = true) -> "أسبوعي (كل ${task.recurrenceInterval} أسبوع)"
            else -> task.recurrencePatternType.ifBlank { "دوري" }
        }

        val summaryAr = buildString {
            append("تكرار: $intervalLabelAr")
            if (startIso.isNotBlank()) append(" • البداية: $startIso")
            if (endIso.isNotBlank()) append(" • النهاية: $endIso")
            if (expectedCount > 0) append(" • الدورات المتوقعة: $expectedCount")
            append(" • ملاحظة: توقف التكرار لا يعني إخلاءً أو فسخ عقد")
        }
        val summaryEn = buildString {
            append("Recurrence: ${task.recurrencePatternType.ifBlank { "recurring" }} (x${task.recurrenceInterval})")
            if (startIso.isNotBlank()) append(" • Start: $startIso")
            if (endIso.isNotBlank()) append(" • End: $endIso")
            if (expectedCount > 0) append(" • Expected cycles: $expectedCount")
            append(" • Stopping recurrence does not imply eviction")
        }

        return RecurrenceCycleAnalysis(
            sourceTaskId = task.id,
            title = task.title,
            unitLabel = unitLabel,
            hasRecurrence = true,
            patternType = task.recurrencePatternType,
            interval = task.recurrenceInterval,
            daysOfWeek = task.recurrenceDaysOfWeek,
            rangeType = task.recurrenceRangeType,
            startDateIso = startIso,
            endDateIso = endIso,
            numberOfOccurrences = task.recurrenceNumberOfOccurrences,
            expectedOccurrencesCount = expectedCount,
            completedWithProofCount = completedWithProof,
            completedWithoutProofCount = completedWithoutProof,
            overdueUnpaidCount = overdueUnpaid,
            upcomingCount = upcoming,
            excludedCancelledOrDuplicateCount = excludedCount,
            stopDoesNotImplyEviction = true,
            summaryAr = summaryAr,
            summaryEn = summaryEn
        )
    }

    private fun computeExpectedOccurrences(
        patternType: String,
        interval: Int,
        startDateIso: String,
        endDateIso: String,
        explicitOccurrences: Int?
    ): Int {
        if (explicitOccurrences != null && explicitOccurrences > 0) return explicitOccurrences
        val startMillis = parseIsoDateMillis(startDateIso) ?: return 0
        val endMillis = parseIsoDateMillis(endDateIso) ?: return 1
        if (endMillis < startMillis) return 0

        val cursor = Calendar.getInstance().apply { timeInMillis = startMillis }
        val stepField = when {
            patternType.contains("day", ignoreCase = true) -> Calendar.DAY_OF_MONTH
            patternType.contains("week", ignoreCase = true) -> Calendar.WEEK_OF_YEAR
            patternType.contains("year", ignoreCase = true) -> Calendar.YEAR
            else -> Calendar.MONTH
        }
        var count = 0
        while (cursor.timeInMillis <= endMillis && count < 500) {
            count++
            cursor.add(stepField, interval.coerceAtLeast(1))
        }
        return count
    }

    fun hasPositivePaymentProof(text: String): Boolean {
        val normalized = Formatters.toLatinDigits(text)
        for (line in normalized.lines()) {
            if (positivePaymentProofRegex.containsMatchIn(line) && !negativePaymentRegex.containsMatchIn(line)) {
                return true
            }
        }
        return false
    }

    fun lineHasPaymentProof(lineText: String): Boolean {
        return positivePaymentProofRegex.containsMatchIn(lineText) &&
            !negativePaymentRegex.containsMatchIn(lineText)
    }

    fun enrichTaskContextually(
        rawTask: MsTodoTask,
        draftItem: DraftTaskLeaseItem,
        listContext: ContextualInferenceMetadata,
        lifecycleState: TaskLifecycleState,
        seenGroupReviewIds: MutableSet<String>,
        referenceTodayMillis: Long = startOfTodayMillis()
    ): Pair<DraftTaskLeaseItem, List<ReviewDataItem>> {
        val reviewItems = mutableListOf<ReviewDataItem>()
        val titleLatin = Formatters.toLatinDigits(rawTask.title).trim()
        val bodyLatin = Formatters.toLatinDigits(rawTask.bodyContent).trim()
        val listInheritedUnit = listContext.parsedUnitName

        // Step 2: Inherit unit ONLY inside single-unit lists when task has no explicit unit.
        // Never treat an already-inherited unit from parseTask as an explicit mention in the task!
        val hadExplicitUnit = draftItem.unitNumbers.isNotEmpty() && !draftItem.inheritedUnitFromList
        val canAggregateInherit = !hadExplicitUnit &&
            listContext.isSingleUnitList &&
            listInheritedUnit.isNotBlank() &&
            !listContext.isMultiUnitBuildingList
        val inheritedUnitApplied = draftItem.inheritedUnitFromList || canAggregateInherit

        val effectiveUnits = when {
            draftItem.inheritedUnitFromList && draftItem.unitNumbers.isNotEmpty() -> draftItem.unitNumbers
            inheritedUnitApplied -> listOf(listInheritedUnit)
            else -> draftItem.unitNumbers
        }
        val primaryUnitLabel = effectiveUnits.firstOrNull().orEmpty()

        // Detect conflict if single-unit list explicitly mentions a DIFFERENT unit inside this task
        if (hadExplicitUnit && listContext.isSingleUnitList && listInheritedUnit.isNotBlank()) {
            val normListUnit = MicrosoftToDoParser.normalizeUnitComparable(listInheritedUnit)
            val mismatchedUnits = effectiveUnits.filter {
                MicrosoftToDoParser.normalizeUnitComparable(it) != normListUnit
            }
            if (mismatchedUnits.isNotEmpty()) {
                val id = "unit-conflict-${rawTask.listId}-${rawTask.id}"
                if (seenGroupReviewIds.add(id)) {
                    reviewItems.add(
                        ReviewDataItem(
                            id = id,
                            sourceListId = rawTask.listId,
                            sourceTaskId = rawTask.id,
                            propertyName = listContext.parsedPropertyName,
                            unitLabel = mismatchedUnits.joinToString(", "),
                            reasonAr = "تعارض وحدة: اسم القائمة يشير إلى ($listInheritedUnit) بينما المهمة تذكر (${mismatchedUnits.joinToString(", ")})",
                            reasonEn = "Unit conflict: list name specifies ($listInheritedUnit) while task mentions (${mismatchedUnits.joinToString(", ")})",
                            rawValue = rawTask.title,
                            sourceLabel = "مهمة: ${rawTask.title}",
                            confidence = 0.45
                        )
                    )
                }
            }
        }

        // Step 3: Temporal classification + strict separation between dueDateTime and completedDateTime
        val dueIso = rawTask.dueDateIso.ifBlank {
            draftItem.dueDateMillis?.let { formatIsoDate(it) }.orEmpty()
        }
        val temporalStatus = classifyTaskTemporalStatus(
            isCompleted = draftItem.isTaskCompleted,
            dueDateIso = dueIso,
            dueDateMillis = draftItem.dueDateMillis,
            isExplicitlyOverdue = draftItem.isExplicitlyOverdue,
            referenceTodayMillis = referenceTodayMillis
        )
        // Strict proof: completedDateTime NEVER counts as rent/payment proof!
        val confirmedPaymentProof = hasPositivePaymentProof("$titleLatin\n$bodyLatin")

        // Step 4 & 5: Gather text sources (task title+body + extracted attachment text) with source tagging
        val textSources = buildList<Pair<String, String>> {
            add("نص المهمة: ${rawTask.title}" to "$titleLatin\n$bodyLatin")
            for (att in draftItem.attachments) {
                if (att.extractedText.isNotBlank()) {
                    add("مرفق (${att.fileName})" to Formatters.toLatinDigits(att.extractedText))
                } else if (att.needsOcr || att.extractionStatus == AttachmentExtractionStatus.NEEDS_OCR_IMAGE ||
                    att.extractionStatus == AttachmentExtractionStatus.NEEDS_OCR_SCANNED_PDF
                ) {
                    val revId = "ocr-pending-${rawTask.listId}-${rawTask.id}-${att.sourceAttachmentId}"
                    if (seenGroupReviewIds.add(revId)) {
                        reviewItems.add(
                            ReviewDataItem(
                                id = revId,
                                sourceListId = rawTask.listId,
                                sourceTaskId = rawTask.id,
                                propertyName = listContext.parsedPropertyName,
                                unitLabel = primaryUnitLabel,
                                reasonAr = "المرفق (${att.fileName}) يحتاج OCR مستقبلاً ولا يمكن استخراج نصه تلقائياً حالياً",
                                reasonEn = "Attachment (${att.fileName}) needs future OCR; no text layer available",
                                rawValue = att.fileName,
                                sourceLabel = "مرفق (${att.fileName})",
                                confidence = 0.0
                            )
                        )
                    }
                }
            }
        }

        val utilities = mutableListOf<UtilityMeterRecord>()
        val obligations = mutableListOf<FinancialObligationItem>()
        val contextualNotes = mutableListOf<EvidenceTaggedNote>()
        var contractStartIso = ""
        var contractEndIso = ""
        var evictionConfirmed = false
        var evictionReason = ""

        val unitOrReviewTarget = primaryUnitLabel

        for ((sourceLabel, sourceText) in textSources) {
            extractUtilitiesFromText(
                text = sourceText,
                sourceLabel = sourceLabel,
                unitLabel = unitOrReviewTarget,
                outUtilities = utilities,
                outReview = reviewItems,
                listId = rawTask.listId,
                taskId = rawTask.id,
                propertyName = listContext.parsedPropertyName,
                seenReviewIds = seenGroupReviewIds
            )
            extractObligationsFromText(
                text = sourceText,
                sourceLabel = sourceLabel,
                unitLabel = unitOrReviewTarget,
                currencyCode = draftItem.currencyCode,
                outObligations = obligations
            )
            extractContractDatesAndHandover(
                text = sourceText,
                sourceLabel = sourceLabel,
                unitLabel = unitOrReviewTarget,
                onContractStart = { if (contractStartIso.isBlank()) contractStartIso = it },
                onContractEnd = { if (contractEndIso.isBlank()) contractEndIso = it },
                onEviction = { reason ->
                    evictionConfirmed = true
                    if (evictionReason.isBlank()) evictionReason = reason
                },
                outNotes = contextualNotes
            )
            collectAmbiguousBareNumbers(
                text = sourceText,
                sourceLabel = sourceLabel,
                rawTask = rawTask,
                propertyName = listContext.parsedPropertyName,
                unitLabel = unitOrReviewTarget,
                seenReviewIds = seenGroupReviewIds,
                outReview = reviewItems
            )
        }

        // Also map people's tenure status (CURRENT_TENANT vs FORMER_TENANT vs ASSOCIATED_ROLE)
        val combinedAllText = textSources.joinToString("\n") { it.second }
        val enrichedPeople = enrichPeopleTenureStatus(
            people = draftItem.people,
            combinedText = combinedAllText,
            sourceLabel = "مهمة: ${rawTask.title}"
        )

        // Upgrade UNIT_RENT_RECORD ONLY if unit inherited cleanly AND explicit rent/lease evidence exists
        // (Remember: notes like T-NOTE or reminders without rent stay NOTE_OR_INFO / TASK_REMINDER!)
        val upgradedRecordKind = when {
            inheritedUnitApplied &&
                draftItem.recordKind == MsTaskRecordKind.NEEDS_REVIEW &&
                draftItem.rentAmount != null && draftItem.rentAmount > 0.0 ->
                MsTaskRecordKind.UNIT_RENT_RECORD
            else -> draftItem.recordKind
        }

        // Recurrence analysis
        val recurrenceAnalysis = analyzeRecurrenceCycle(
            task = rawTask,
            unitLabel = primaryUnitLabel,
            lifecycleState = lifecycleState,
            temporalStatus = temporalStatus,
            hasExplicitPaymentProof = confirmedPaymentProof,
            referenceTodayMillis = referenceTodayMillis
        )

        // Check existing needsReview flags on draftItem
        if (draftItem.needsReview) {
            val revId = "task-review-${rawTask.listId}-${rawTask.id}"
            if (seenGroupReviewIds.add(revId)) {
                reviewItems.add(
                    ReviewDataItem(
                        id = revId,
                        sourceListId = rawTask.listId,
                        sourceTaskId = rawTask.id,
                        propertyName = listContext.parsedPropertyName,
                        unitLabel = primaryUnitLabel,
                        reasonAr = draftItem.reviewReasonsAr.joinToString(" • ").ifBlank {
                            "بيانات المهمة (${rawTask.title}) تحتاج مراجعة وتأكيد"
                        },
                        reasonEn = draftItem.reviewReasonsEn.joinToString(" • ").ifBlank {
                            "Task (${rawTask.title}) requires review before import"
                        },
                        rawValue = rawTask.title,
                        sourceLabel = "مهمة: ${rawTask.title}",
                        confidence = 0.4
                    )
                )
            }
        }

        // Link attachment extraction notes into contextualNotes cleanly
        draftItem.attachments.forEach { att ->
            if (att.extractedText.isNotBlank()) {
                contextualNotes.add(
                    EvidenceTaggedNote(
                        category = "ATTACHMENT_EXTRACTED",
                        text = att.extractedText.take(240),
                        sourceLabel = "مرفق (${att.fileName})",
                        unitLabel = primaryUnitLabel,
                        attachmentId = att.sourceAttachmentId,
                        needsReview = false
                    )
                )
            }
        }

        val confidenceScore = computeTaskConfidence(
            recordKind = upgradedRecordKind,
            unitsCount = effectiveUnits.size,
            inheritedUnit = inheritedUnitApplied,
            hasConfirmedRent = (draftItem.rentAmount ?: 0.0) > 0.0,
            peopleCount = enrichedPeople.size,
            needsReview = draftItem.needsReview
        )

        val enrichedTask = draftItem.copy(
            recordKind = upgradedRecordKind,
            unitNumbers = effectiveUnits,
            people = enrichedPeople,
            hasExplicitPaymentProof = confirmedPaymentProof,
            temporalStatus = temporalStatus,
            lifecycleState = lifecycleState,
            dueDateIso = dueIso,
            completedDateTimeIso = rawTask.completedDateTimeIso,
            inheritedUnitFromList = inheritedUnitApplied,
            confidenceScore = confidenceScore,
            recurrenceAnalysis = recurrenceAnalysis,
            extractedUtilities = utilities.distinctBy { it.fieldType to it.value },
            extractedObligations = obligations.distinctBy { Triple(it.kind, it.amount, it.description) },
            contextualNotes = contextualNotes,
            contractStartDateIso = contractStartIso,
            contractEndDateIso = contractEndIso,
            contractStartMillis = parseIsoDateMillis(contractStartIso),
            contractEndMillis = parseIsoDateMillis(contractEndIso),
            evictionConfirmed = evictionConfirmed,
            evictionReason = evictionReason,
            sourceEvidenceLabel = "قائمة: ${listContext.rawListName} -> مهمة: ${rawTask.title}"
        )

        return enrichedTask to reviewItems
    }

    /**
     * الخطوات 6، 7، 8: بناء ملخص السياق الموحد لكل وحدة وتجميع قائمة «بيانات تحتاج مراجعة».
     */
    fun buildGroupContextualSummary(
        bundle: MsToDoRawListBundle,
        propertyName: String,
        listContext: ContextualInferenceMetadata,
        items: List<DraftTaskLeaseItem>,
        taskReviewItems: List<ReviewDataItem>
    ): Triple<List<UnitContextualSummary>, List<ReviewDataItem>, List<DraftTaskLeaseItem>> {
        val groupReviews = taskReviewItems.toMutableList()
        val updatedItems = items.toMutableList()

        // Link recurring occurrences within the list to enrich RecurrenceCycleAnalysis
        val recurringGroups = items.filter { it.recurrenceAnalysis != null }
        val siblingRawByTitle = bundle.tasks.groupBy {
            LeadAndTenantDedupHelper.normalizeArabicComparable(Formatters.toLatinDigits(it.title))
        }
        updatedItems.forEachIndexed { idx, item ->
            val rec = item.recurrenceAnalysis ?: return@forEachIndexed
            val rawTask = bundle.tasks.getOrNull(idx) ?: return@forEachIndexed
            val normTitle = LeadAndTenantDedupHelper.normalizeArabicComparable(Formatters.toLatinDigits(rawTask.title))
            val siblings = siblingRawByTitle[normTitle].orEmpty()
            if (siblings.size > 1) {
                updatedItems[idx] = item.copy(
                    recurrenceAnalysis = analyzeRecurrenceCycle(
                        task = rawTask,
                        unitLabel = item.unitNumbers.firstOrNull().orEmpty(),
                        lifecycleState = item.lifecycleState,
                        temporalStatus = item.temporalStatus,
                        hasExplicitPaymentProof = item.hasExplicitPaymentProof,
                        siblingOccurrences = siblings
                    ) ?: rec
                )
            }
        }

        // Partition items by normalized unit label (or UNASSIGNED if no unit)
        val unitBuckets = linkedMapOf<String, MutableList<DraftTaskLeaseItem>>()
        val unitDisplayNames = linkedMapOf<String, String>()

        for (item in updatedItems) {
            if (item.unitNumbers.isEmpty()) {
                val key = "__NO_UNIT__"
                unitBuckets.getOrPut(key) { mutableListOf() }.add(item)
                unitDisplayNames[key] = ""
            } else {
                for (u in item.unitNumbers) {
                    val key = MicrosoftToDoParser.normalizeUnitComparable(u)
                    unitBuckets.getOrPut(key) { mutableListOf() }.add(item)
                    unitDisplayNames.putIfAbsent(key, u)
                }
            }
        }

        val unitSummaries = mutableListOf<UnitContextualSummary>()
        for ((bucketKey, bucketItems) in unitBuckets) {
            if (bucketKey == "__NO_UNIT__") continue
            val unitLabel = unitDisplayNames[bucketKey].orEmpty()

            // Detect conflicting rents for the SAME unit (active tasks only)
            val distinctConfirmedRents = bucketItems
                .filter { it.lifecycleState == TaskLifecycleState.ACTIVE && (it.rentAmount ?: 0.0) > 0.0 }
                .mapNotNull { it.rentAmount }
                .distinct()
            if (distinctConfirmedRents.size > 1) {
                groupReviews.add(
                    ReviewDataItem(
                        id = "rent-conflict-${bundle.list.id}-$bucketKey",
                        sourceListId = bundle.list.id,
                        propertyName = propertyName,
                        unitLabel = unitLabel,
                        reasonAr = "تعارض في قيمة الإيجار للوحدة ($unitLabel): ${distinctConfirmedRents.joinToString(" مقابل ")}",
                        reasonEn = "Conflicting rent values for unit ($unitLabel): ${distinctConfirmedRents.joinToString(" vs ")}",
                        rawValue = distinctConfirmedRents.joinToString(" / "),
                        sourceLabel = "قائمة: ${bundle.list.displayName}",
                        confidence = 0.5
                    )
                )
            }

            // Detect conflicting active current tenant names for the SAME unit
            val activeTenants = bucketItems
                .filter { it.lifecycleState == TaskLifecycleState.ACTIVE }
                .flatMap { task ->
                    task.people
                        .filter {
                            it.tenureStatus == TenantTenureStatus.CURRENT_TENANT &&
                                (it.role == UnitPersonRole.TENANT || it.role == UnitPersonRole.CONTRACT_HOLDER)
                        }
                        .map { person ->
                            ContextualPersonRelation(
                                person = person,
                                tenureStatus = TenantTenureStatus.CURRENT_TENANT,
                                unitLabel = unitLabel,
                                confidence = person.confidenceScore,
                                sourceLabel = person.sourceEvidenceLabel.ifBlank { "مهمة: ${task.rawTitle}" },
                                notes = person.notes
                            )
                        }
            }.let { mergeUnitContextualPersons(it) }

            val formerTenants = bucketItems
                .flatMap { task ->
                    task.people
                        .filter { it.tenureStatus == TenantTenureStatus.FORMER_TENANT }
                        .map { person ->
                            ContextualPersonRelation(
                                person = person,
                                tenureStatus = TenantTenureStatus.FORMER_TENANT,
                                unitLabel = unitLabel,
                                confidence = person.confidenceScore,
                                sourceLabel = person.sourceEvidenceLabel.ifBlank { "مهمة: ${task.rawTitle}" },
                                notes = person.notes
                            )
                        }
                }.let { mergeUnitContextualPersons(it) }

            val associatedRoles = bucketItems
                .flatMap { task ->
                    task.people
                        .filter {
                            it.tenureStatus == TenantTenureStatus.ASSOCIATED_ROLE ||
                                it.role == UnitPersonRole.OWNER ||
                                it.role == UnitPersonRole.RESIDENCE_MANAGER ||
                                it.role == UnitPersonRole.PAYMENT_MANAGER ||
                                it.role == UnitPersonRole.CONTACT_PERSON
                        }
                        .map { person ->
                            ContextualPersonRelation(
                                person = person,
                                tenureStatus = TenantTenureStatus.ASSOCIATED_ROLE,
                                unitLabel = unitLabel,
                                confidence = person.confidenceScore,
                                sourceLabel = person.sourceEvidenceLabel.ifBlank { "مهمة: ${task.rawTitle}" },
                                notes = person.notes
                            )
                        }
                }.let { mergeUnitContextualPersons(it, matchRoleToo = true) }

            val allUtilities = bucketItems.flatMap { it.extractedUtilities }
                .distinctBy { it.fieldType to it.value }
            val allObligations = bucketItems.flatMap { it.extractedObligations }
                .distinctBy { Triple(it.kind, it.amount, it.description) }
            val allRecurrences = bucketItems.mapNotNull { it.recurrenceAnalysis }
                .distinctBy { it.title to it.startDateIso }
            val allNotes = bucketItems.flatMap { it.contextualNotes }
            val handoverNotes = allNotes.filter { it.category == "HANDOVER_EVICTION" }
            val maintNotes = bucketItems.filter { it.recordKind == MsTaskRecordKind.MAINTENANCE_EXPENSE }
                .map {
                    EvidenceTaggedNote(
                        category = "MAINTENANCE",
                        text = it.rawTitle + (it.expenseAmount?.let { amt -> " ($amt ${it.currencyCode})" } ?: ""),
                        sourceLabel = "مهمة: ${it.rawTitle}",
                        unitLabel = unitLabel
                    )
                } + allNotes.filter { it.category == "MAINTENANCE" }
            val generalNotes = allNotes.filter { it.category == "GENERAL_NOTE" || it.category == "ATTACHMENT_EXTRACTED" }
            val attSources = bucketItems.flatMap { it.attachments }.map { "${it.fileName} [${it.extractionStatus.arabicLabel}]" }.distinct()

            val unitReviewItems = groupReviews.filter {
                it.unitLabel.isBlank() ||
                    MicrosoftToDoParser.normalizeUnitComparable(it.unitLabel) == bucketKey
            }

            val firstConfirmedLease = bucketItems.firstOrNull {
                it.recordKind == MsTaskRecordKind.UNIT_RENT_RECORD && (it.rentAmount ?: 0.0) > 0.0
            }

            unitSummaries.add(
                UnitContextualSummary(
                    propertyName = propertyName,
                    unitLabel = unitLabel,
                    listContextSource = listContext.inferenceSource,
                    isInheritedFromListName = bucketItems.any { it.inheritedUnitFromList },
                    confidence = bucketItems.maxOfOrNull { it.confidenceScore } ?: listContext.confidence,
                    currentTenants = activeTenants,
                    formerTenants = formerTenants,
                    associatedRoles = associatedRoles,
                    confirmedRentAmount = if (distinctConfirmedRents.size == 1) distinctConfirmedRents.first() else firstConfirmedLease?.rentAmount,
                    currencyCode = firstConfirmedLease?.currencyCode ?: "SAR",
                    paymentCycle = firstConfirmedLease?.paymentCycle ?: PaymentCycle.MONTHLY,
                    explicitEjarNumber = bucketItems.firstNotNullOfOrNull { it.explicitEjarContractNumber.takeIf { s -> s.isNotBlank() } }.orEmpty(),
                    contractStartDateIso = bucketItems.firstNotNullOfOrNull { it.contractStartDateIso.takeIf { s -> s.isNotBlank() } }.orEmpty(),
                    contractEndDateIso = bucketItems.firstNotNullOfOrNull { it.contractEndDateIso.takeIf { s -> s.isNotBlank() } }.orEmpty(),
                    utilities = allUtilities,
                    obligations = allObligations,
                    recurrenceCycles = allRecurrences,
                    handoverAndEvictionNotes = handoverNotes,
                    maintenanceNotes = maintNotes,
                    generalNotes = generalNotes,
                    attachmentSources = attSources,
                    reviewItems = unitReviewItems,
                    hasEvictionConfirmed = bucketItems.any { it.evictionConfirmed },
                    hasActiveDebtOrArrears = allObligations.any { it.kind == FinancialObligationKind.DEBT_ARREARS && !it.isPaid }
                )
            )
        }

        // Also flag single-unit list if list classification is NEEDS_REVIEW or confidence is low
        if (listContext.confidence < 0.65 && groupReviews.none { it.sourceListId == bundle.list.id && it.sourceTaskId.isBlank() }) {
            groupReviews.add(
                ReviewDataItem(
                    id = "list-lowconf-${bundle.list.id}",
                    sourceListId = bundle.list.id,
                    propertyName = propertyName,
                    unitLabel = listContext.parsedUnitName,
                    reasonAr = "تصنيف القائمة «${bundle.list.displayName}» منخفض الثقة ويحتاج مراجعة",
                    reasonEn = "List classification for '${bundle.list.displayName}' has low confidence",
                    rawValue = bundle.list.displayName,
                    sourceLabel = "قائمة: ${bundle.list.displayName}",
                    confidence = listContext.confidence
                )
            )
        }

        return Triple(unitSummaries, groupReviews.distinctBy { it.id }, updatedItems)
    }

    /**
     * تدقيق عدد المهام (Active Tasks Count Audit):
     * يضمن تساوي:
     * totalTasks == completedTasks + incompleteTasks
     * totalTasks == tasksWithDueDate + tasksWithoutDueDate
     * totalTasks == completedWithDueDate + overdueUnpaid + upcoming + completedGeneral + openNotes + cancelled + duplicate
     */
    fun buildActiveTasksCountAudit(groups: List<DraftPropertyGroup>): ActiveTasksCountAudit {
        val allItems = groups.flatMap { it.items }
        var completed = 0
        var incomplete = 0
        var withDue = 0
        var withoutDue = 0
        var completedWithDue = 0
        var overdueUnpaid = 0
        var upcoming = 0
        var completedGeneral = 0
        var openNotes = 0
        var cancelled = 0
        var duplicate = 0
        var needsReview = 0
        var completedScheduledNonPayment = 0
        var confirmedPaidTasks = 0

        for (item in allItems) {
            if (item.isTaskCompleted) completed++ else incomplete++
            val hasDue = item.dueDateIso.isNotBlank() || item.dueDateMillis != null
            if (hasDue) withDue++ else withoutDue++

            if (item.needsReview) needsReview++
            if (item.hasExplicitPaymentProof) confirmedPaidTasks++
            if (item.isTaskCompleted && hasDue && !item.hasExplicitPaymentProof) {
                completedScheduledNonPayment++
            }

            when (item.lifecycleState) {
                TaskLifecycleState.CANCELLED -> cancelled++
                TaskLifecycleState.DUPLICATE -> duplicate++
                TaskLifecycleState.ACTIVE -> {
                    when (item.temporalStatus) {
                        TaskTemporalStatus.COMPLETED_WITH_DUE_DATE -> completedWithDue++
                        TaskTemporalStatus.OVERDUE_UNPAID -> overdueUnpaid++
                        TaskTemporalStatus.UPCOMING -> upcoming++
                        TaskTemporalStatus.COMPLETED_GENERAL -> completedGeneral++
                        TaskTemporalStatus.OPEN_NOTE_OR_FOLLOWUP -> openNotes++
                    }
                }
            }
        }

        return ActiveTasksCountAudit(
            totalTasks = allItems.size,
            completedTasks = completed,
            incompleteTasks = incomplete,
            tasksWithDueDate = withDue,
            tasksWithoutDueDate = withoutDue,
            completedWithDueDateCount = completedWithDue,
            overdueUnpaidCount = overdueUnpaid,
            upcomingCount = upcoming,
            completedGeneralCount = completedGeneral,
            openNotesOrFollowUpsCount = openNotes,
            cancelledCount = cancelled,
            duplicateCount = duplicate,
            needsReviewTasksCount = needsReview,
            completedScheduledNonPaymentCount = completedScheduledNonPayment,
            confirmedPaidPaymentTasksCount = confirmedPaidTasks
        )
    }

    private fun extractUtilitiesFromText(
        text: String,
        sourceLabel: String,
        unitLabel: String,
        outUtilities: MutableList<UtilityMeterRecord>,
        outReview: MutableList<ReviewDataItem>,
        listId: String,
        taskId: String,
        propertyName: String,
        seenReviewIds: MutableSet<String>
    ) {
        for (line in text.lines()) {
            val trimmed = line.trim()
            if (trimmed.isBlank()) continue
            elecAccountRegex.findAll(trimmed).forEach { m ->
                val v = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (v.isNotBlank()) {
                    outUtilities.add(
                        UtilityMeterRecord(
                            fieldType = UtilityFieldType.ELECTRICITY_ACCOUNT,
                            value = v,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            elecMeterRegex.findAll(trimmed).forEach { m ->
                val v = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (v.isNotBlank()) {
                    outUtilities.add(
                        UtilityMeterRecord(
                            fieldType = UtilityFieldType.ELECTRICITY_METER,
                            value = v,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            waterAccountRegex.findAll(trimmed).forEach { m ->
                val v = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (v.isNotBlank()) {
                    outUtilities.add(
                        UtilityMeterRecord(
                            fieldType = UtilityFieldType.WATER_ACCOUNT,
                            value = v,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            waterMeterRegex.findAll(trimmed).forEach { m ->
                val v = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (v.isNotBlank()) {
                    outUtilities.add(
                        UtilityMeterRecord(
                            fieldType = UtilityFieldType.WATER_METER,
                            value = v,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            subscriberNumberRegex.findAll(trimmed).forEach { m ->
                val v = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (v.isNotBlank()) {
                    outUtilities.add(
                        UtilityMeterRecord(
                            fieldType = UtilityFieldType.SUBSCRIBER_NUMBER,
                            value = v,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            // Generic "عداد" without water/electricity specification -> preserve safely in review queue
            if (!elecMeterRegex.containsMatchIn(trimmed) && !waterMeterRegex.containsMatchIn(trimmed)) {
                genericMeterWithoutTypeRegex.find(trimmed)?.let { m ->
                    val v = m.groupValues[1].trim()
                    if (v.isNotBlank()) {
                        val revId = "ambig-meter-$listId-$taskId-$v"
                        if (seenReviewIds.add(revId)) {
                            outReview.add(
                                ReviewDataItem(
                                    id = revId,
                                    sourceListId = listId,
                                    sourceTaskId = taskId,
                                    propertyName = propertyName,
                                    unitLabel = unitLabel,
                                    reasonAr = "رقم عداد ($v) غير محدد النوع (كهرباء أم مياه)",
                                    reasonEn = "Meter number ($v) type unclear (electricity vs water)",
                                    rawValue = v,
                                    sourceLabel = sourceLabel,
                                    confidence = 0.5
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun extractObligationsFromText(
        text: String,
        sourceLabel: String,
        unitLabel: String,
        currencyCode: String,
        outObligations: MutableList<FinancialObligationItem>
    ) {
        for (line in text.lines()) {
            val trimmed = line.trim()
            if (trimmed.isBlank()) continue
            val lineProof = lineHasPaymentProof(trimmed)

            securityDepositRegex.find(trimmed)?.let { m ->
                val amt = m.groupValues[1].replace(",", "").toDoubleOrNull()
                if (amt != null && amt > 0.0) {
                    outObligations.add(
                        FinancialObligationItem(
                            kind = FinancialObligationKind.SECURITY_DEPOSIT,
                            amount = amt,
                            currencyCode = currencyCode,
                            description = trimmed,
                            hasExplicitPaymentProof = lineProof,
                            isPaid = lineProof,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            brokerageRegex.find(trimmed)?.let { m ->
                val amt = m.groupValues[1].replace(",", "").toDoubleOrNull()
                if (amt != null && amt > 0.0) {
                    outObligations.add(
                        FinancialObligationItem(
                            kind = FinancialObligationKind.BROKERAGE,
                            amount = amt,
                            currencyCode = currencyCode,
                            description = trimmed,
                            hasExplicitPaymentProof = lineProof,
                            isPaid = lineProof,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            earlyCancellationRegex.find(trimmed)?.let { m ->
                val amt = m.groupValues[1].replace(",", "").toDoubleOrNull()
                if (amt != null && amt > 0.0) {
                    outObligations.add(
                        FinancialObligationItem(
                            kind = FinancialObligationKind.EARLY_CANCELLATION,
                            amount = amt,
                            currencyCode = currencyCode,
                            description = trimmed,
                            hasExplicitPaymentProof = lineProof,
                            isPaid = lineProof,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            debtArrearsRegex.find(trimmed)?.let { m ->
                val amt = m.groupValues[1].replace(",", "").toDoubleOrNull()
                if (amt != null && amt > 0.0) {
                    outObligations.add(
                        FinancialObligationItem(
                            kind = FinancialObligationKind.DEBT_ARREARS,
                            amount = amt,
                            currencyCode = currencyCode,
                            description = trimmed,
                            hasExplicitPaymentProof = lineProof,
                            isPaid = lineProof,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
            paymentMethodTermsRegex.find(trimmed)?.let { m ->
                val termDesc = m.groupValues[1].trim()
                if (termDesc.isNotBlank()) {
                    outObligations.add(
                        FinancialObligationItem(
                            kind = FinancialObligationKind.PAYMENT_METHOD_TERMS,
                            amount = null,
                            currencyCode = currencyCode,
                            description = termDesc,
                            hasExplicitPaymentProof = false,
                            isPaid = false,
                            unitLabel = unitLabel,
                            sourceLabel = sourceLabel,
                            rawSnippet = trimmed
                        )
                    )
                }
            }
        }
    }

    private fun extractContractDatesAndHandover(
        text: String,
        sourceLabel: String,
        unitLabel: String,
        onContractStart: (String) -> Unit,
        onContractEnd: (String) -> Unit,
        onEviction: (String) -> Unit,
        outNotes: MutableList<EvidenceTaggedNote>
    ) {
        contractStartRegex.find(text)?.let { m ->
            val norm = normalizeSlashOrDashToIso(m.groupValues[1])
            if (norm.isNotBlank()) onContractStart(norm)
        }
        contractEndRegex.find(text)?.let { m ->
            val norm = normalizeSlashOrDashToIso(m.groupValues[1])
            if (norm.isNotBlank()) onContractEnd(norm)
        }

        for (line in text.lines()) {
            val trimmed = line.trim()
            if (trimmed.isBlank()) continue
            val lower = trimmed.lowercase()
            when {
                confirmedEvictionRegex.containsMatchIn(trimmed) -> {
                    onEviction(trimmed)
                    outNotes.add(
                        EvidenceTaggedNote(
                            category = "HANDOVER_EVICTION",
                            text = trimmed,
                            sourceLabel = sourceLabel,
                            unitLabel = unitLabel
                        )
                    )
                }
                lower.contains("تسليم") || lower.contains("استلام") || lower.contains("إخلاء") ||
                    lower.contains("اخلاء") || lower.contains("handover") || lower.contains("eviction") -> {
                    outNotes.add(
                        EvidenceTaggedNote(
                            category = "HANDOVER_EVICTION",
                            text = trimmed,
                            sourceLabel = sourceLabel,
                            unitLabel = unitLabel
                        )
                    )
                }
                lower.contains("صيانة") || lower.contains("إصلاح") || lower.contains("عطل") || lower.contains("maintenance") -> {
                    outNotes.add(
                        EvidenceTaggedNote(
                            category = "MAINTENANCE",
                            text = trimmed,
                            sourceLabel = sourceLabel,
                            unitLabel = unitLabel
                        )
                    )
                }
                lower.startsWith("ملاحظة") || lower.startsWith("تنبيه") || lower.startsWith("note") -> {
                    outNotes.add(
                        EvidenceTaggedNote(
                            category = "GENERAL_NOTE",
                            text = trimmed,
                            sourceLabel = sourceLabel,
                            unitLabel = unitLabel
                        )
                    )
                }
            }
        }
    }

    private fun collectAmbiguousBareNumbers(
        text: String,
        sourceLabel: String,
        rawTask: MsTodoTask,
        propertyName: String,
        unitLabel: String,
        seenReviewIds: MutableSet<String>,
        outReview: MutableList<ReviewDataItem>
    ) {
        for (line in text.lines()) {
            val trimmed = line.trim()
            if (isolatedNumericLineRegex.matches(trimmed)) {
                val revId = "bare-num-${rawTask.listId}-${rawTask.id}-$trimmed"
                if (seenReviewIds.add(revId)) {
                    outReview.add(
                        ReviewDataItem(
                            id = revId,
                            sourceListId = rawTask.listId,
                            sourceTaskId = rawTask.id,
                            propertyName = propertyName,
                            unitLabel = unitLabel,
                            reasonAr = "رقم مجرد بدون دلالة واضحة ($trimmed) — لم يُحوّل تلقائياً إلى جوال أو عداد أو مبلغ",
                            reasonEn = "Unlabeled bare number ($trimmed) — not assumed as phone, meter, or amount",
                            rawValue = trimmed,
                            sourceLabel = sourceLabel,
                            confidence = 0.25
                        )
                    )
                }
            }
        }
    }

    private fun mergeUnitContextualPersons(
        relations: List<ContextualPersonRelation>,
        matchRoleToo: Boolean = false
    ): List<ContextualPersonRelation> {
        val merged = mutableListOf<ContextualPersonRelation>()
        for (rel in relations) {
            val relNameKey = LeadAndTenantDedupHelper.normalizeNameKey(rel.person.fullName)
                .replace(Regex("""(?<=^|\s)عبد\s+"""), "عبد")
            val relPhoneKey = LeadAndTenantDedupHelper.normalizePhoneKey(rel.person.primaryPhone)

            val idx = merged.indexOfFirst { existing ->
                val exNameKey = LeadAndTenantDedupHelper.normalizeNameKey(existing.person.fullName)
                    .replace(Regex("""(?<=^|\s)عبد\s+"""), "عبد")
                val exPhoneKey = LeadAndTenantDedupHelper.normalizePhoneKey(existing.person.primaryPhone)
                val roleOk = !matchRoleToo || existing.person.role == rel.person.role
                val samePhone = relPhoneKey.isNotBlank() && exPhoneKey == relPhoneKey && roleOk
                val phonesCompatible = exPhoneKey.isBlank() || relPhoneKey.isBlank() || exPhoneKey == relPhoneKey
                val sameName = roleOk && phonesCompatible && relNameKey.isNotBlank() && exNameKey == relNameKey
                samePhone || sameName
            }
            if (idx >= 0) {
                val prev = merged[idx]
                val updatedPerson = prev.person.copy(
                    primaryPhone = prev.person.primaryPhone.ifBlank { rel.person.primaryPhone },
                    whatsappLink = prev.person.whatsappLink.ifBlank { rel.person.whatsappLink },
                    notes = listOf(prev.person.notes, rel.person.notes).filter { it.isNotBlank() }.distinct().joinToString("\n")
                )
                merged[idx] = prev.copy(
                    person = updatedPerson,
                    confidence = maxOf(prev.confidence, rel.confidence)
                )
            } else {
                merged.add(rel)
            }
        }
        return merged
    }

    private fun enrichPeopleTenureStatus(
        people: List<DraftPersonItem>,
        combinedText: String,
        sourceLabel: String
    ): List<DraftPersonItem> {
        if (people.isEmpty()) return emptyList()
        val taskHasFormerMarker = formerTenantRegex.containsMatchIn(combinedText)
        return people.map { person ->
            val personSnippet = "${person.notes}\n${person.fullName}"
            val isExplicitFormer = formerTenantRegex.containsMatchIn(personSnippet) ||
                (taskHasFormerMarker && !currentTenantRegex.containsMatchIn(personSnippet) &&
                    (person.role == UnitPersonRole.TENANT || person.role == UnitPersonRole.CONTRACT_HOLDER))
            val isAssociatedRole = person.role == UnitPersonRole.OWNER ||
                person.role == UnitPersonRole.RESIDENCE_MANAGER ||
                person.role == UnitPersonRole.PAYMENT_MANAGER ||
                person.role == UnitPersonRole.CONTACT_PERSON
            val tenure = when {
                isExplicitFormer -> TenantTenureStatus.FORMER_TENANT
                isAssociatedRole -> TenantTenureStatus.ASSOCIATED_ROLE
                else -> TenantTenureStatus.CURRENT_TENANT
            }
            person.copy(
                tenureStatus = tenure,
                sourceEvidenceLabel = person.sourceEvidenceLabel.ifBlank { sourceLabel }
            )
        }
    }

    private fun computeTaskConfidence(
        recordKind: MsTaskRecordKind,
        unitsCount: Int,
        inheritedUnit: Boolean,
        hasConfirmedRent: Boolean,
        peopleCount: Int,
        needsReview: Boolean
    ): Double {
        if (recordKind == MsTaskRecordKind.NEEDS_REVIEW || needsReview) return 0.45
        var score = 0.7
        if (unitsCount > 0) score += if (inheritedUnit) 0.08 else 0.12
        if (hasConfirmedRent) score += 0.1
        if (peopleCount > 0) score += 0.05
        return score.coerceIn(0.1, 0.99)
    }

    private fun normalizeSlashOrDashToIso(raw: String): String {
        val clean = Formatters.toLatinDigits(raw).trim().replace('/', '-')
        val parts = clean.split('-')
        if (parts.size != 3) return ""
        val p1 = parts[0].toIntOrNull() ?: return ""
        val p2 = parts[1].toIntOrNull() ?: return ""
        val p3 = parts[2].toIntOrNull() ?: return ""
        return when {
            p1 > 1900 && p2 in 1..12 && p3 in 1..31 ->
                "%04d-%02d-%02d".format(Locale.US, p1, p2, p3)
            p3 > 1900 && p2 in 1..12 && p1 in 1..31 ->
                "%04d-%02d-%02d".format(Locale.US, p3, p2, p1)
            else -> ""
        }
    }

    private fun parseIsoDateMillis(iso: String): Long? {
        if (iso.isBlank()) return null
        val trimmed = iso.trim().take(10)
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }
            sdf.parse(trimmed)?.time
        } catch (_: Exception) {
            null
        }
    }

    private fun formatIsoDate(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return sdf.format(millis)
    }
}
