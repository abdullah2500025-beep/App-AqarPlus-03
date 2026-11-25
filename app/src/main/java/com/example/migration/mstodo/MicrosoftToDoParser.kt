package com.example.migration.mstodo

import com.example.data.local.ExpenseEntity
import com.example.data.local.ImportItemLogEntity
import com.example.data.local.LeadAndTenantDedupHelper
import com.example.data.local.LeaseGroupEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.utils.Formatters
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object MicrosoftToDoParser {

    private val arabicMonths = mapOf(
        "يناير" to 1, "كانون الثاني" to 1, "jan" to 1, "january" to 1,
        "فبراير" to 2, "شباط" to 2, "feb" to 2, "february" to 2,
        "مارس" to 3, "آذار" to 3, "اذار" to 3, "mar" to 3, "march" to 3,
        "أبريل" to 4, "ابريل" to 4, "نيسان" to 4, "apr" to 4, "april" to 4,
        "مايو" to 5, "أيار" to 5, "ايار" to 5, "may" to 5,
        "يونيو" to 6, "حزيران" to 6, "jun" to 6, "june" to 6,
        "يوليو" to 7, "تموز" to 7, "jul" to 7, "july" to 7,
        "أغسطس" to 8, "اغسطس" to 8, "آب" to 8, "اب" to 8, "aug" to 8, "august" to 8,
        "سبتمبر" to 9, "أيلول" to 9, "ايلول" to 9, "sep" to 9, "sept" to 9, "september" to 9,
        "أكتوبر" to 10, "اكتوبر" to 10, "تشرين الأول" to 10, "تشرين الاول" to 10, "oct" to 10, "october" to 10,
        "نوفمبر" to 11, "تشرين الثاني" to 11, "nov" to 11, "november" to 11,
        "ديسمبر" to 12, "كانون الأول" to 12, "كانون الاول" to 12, "dec" to 12, "december" to 12
    )

    private val urlRegex = Regex("""https?://[^\s<>\]\)"']+""", RegexOption.IGNORE_CASE)
    private val waLinkRegex = Regex(
        """https?://(?:wa\.me|api\.whatsapp\.com|chat\.whatsapp\.com)[^\s<>\]\)"']*""",
        RegexOption.IGNORE_CASE
    )
    private val phoneRegex = Regex("""(?:\+|00)?\d[\d\s\-().]{6,16}\d""")
    private val nonPhoneLabelAndNumberRegex = Regex(
        """(?:رقم\s*(?:الهوية|هوية|الإقامة|الاقامة|العداد|عداد|الحساب|حساب(?:\s*(?:ال)?(?:كهرباء|مياه|ماء))?|المشترك|مشترك|الاشتراك|اشتراك|العقد|عقد(?:\s*إيجار|\s*ايجار)?|الفاتورة|الوحدة)|حساب\s*(?:ال)?(?:كهرباء|مياه|ماء)|هوية|إقامة|اقامة|حفيظة|جواز|عداد|ايبان|آيبان|مشترك|شقة|وحدة|فيلا|محل|مكتب|national\s*id|id\s*(?:no\.?|number)?|iqama|meter(?:\s*(?:no\.?|number))?|iban|account(?:\s*(?:no\.?|number))?|electricity\s*account|water\s*account|subscriber(?:\s*(?:no\.?|number))?|contract(?:\s*(?:no\.?|number))?|ejar(?:\s*(?:contract|no\.?|number))?)\s*[:\-]?\s*[A-Za-z\-]*\d[\d\s\-]{3,20}""",
        RegexOption.IGNORE_CASE
    )

    private val rentKeywordRegex = Regex(
        """(?:إيجار|ايجار|الايجار|الإيجار|اجار|مبلغ\s*الإيجار|قيمة\s*الإيجار|القسط\s*الشهري|rent|monthly\s*rent|annual\s*rent)\s*[:\-]?\s*(\d{2,7}(?:[.,]\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val currencyNumberRegex = Regex(
        """(\d{2,7}(?:[.,]\d{1,2})?)\s*(?:ريال|ر\.س|رس|sar|sr|درهم|aed|دينار|kwd|usd|دولار|\$|€|£)""",
        RegexOption.IGNORE_CASE
    )
    private val strongMaintenanceRegex = Regex(
        """(?:صيانة|إصلاح|اصلاح|تصليح|عطل|أعطال|سباكة|كهرباء|تكييف|مكيف|مضخة|خزان|مصعد|فاتورة|فواتير|مشتريات|مصروف|مصاريف|repair|repairs|maintenance|plumbing|electrical|hvac|invoice|invoices|expense|expenses|utility|utilities)""",
        RegexOption.IGNORE_CASE
    )
    private val minorUpkeepRegex = Regex(
        """(?:دهان|تنظيف|نظافة|حراسة|paint|painting|cleaning|security)""",
        RegexOption.IGNORE_CASE
    )
    private val vagueNumberQualifiers = listOf(
        "تقريبا", "تقريباً", "حوالي", "متوقع", "احتمال", "ممكن", "نقدر", "عرض سعر",
        "تسعيرة", "تقدير", "تقديري", "غير مؤكد", "approx", "approximately", "around", "estimate", "maybe"
    )
    private val nonFinanceIdPrefixes = listOf(
        "هوية", "اقامة", "إقامة", "عداد", "ايبان", "حساب", "رقم حساب", "حساب كهرباء", "حساب مياه",
        "مشترك", "اشتراك", "جوال", "هاتف", "واتساب", "عقد رقم",
        "id", "iqama", "meter", "iban", "account", "subscriber", "phone", "mobile"
    )
    private val multiUnitRegex = Regex(
        """(?:شقة|شقق|وحدة|وحدات|محل|محلات|فيلا|فلل|مكتب|مكاتب|غرفة|غرف|دور|apt|apartment|unit|units|shop|villa|office)\s*(?:رقم|no\.?|#)?\s*(\d+(?:\s*(?:و|&|,|،|/|\+)\s*\d+)*)""",
        RegexOption.IGNORE_CASE
    )
    private val simpleNumberPrefixUnitRegex = Regex(
        """^\s*(?:رقم|#)?\s*(\d{1,4}(?:\s*(?:و|&|,|،)\s*\d{1,4})*)\s*(?:[-–—:]|$)"""
    )
    private val ejarRegex = Regex(
        """(?:(?:رقم\s*عقد\s*(?:منصة\s*)?إيجار|عقد\s*إيجار\s*رقم|منصة\s*إيجار|ejar\s*(?:contract|no\.?|#)?)\s*[:\-]?\s*([A-Za-z0-9\-]{5,24})|\b(EJ-[A-Za-z0-9\-]{4,20})\b)""",
        RegexOption.IGNORE_CASE
    )
    private val arabicTimeRegex = Regex(
        """(?:الساعة|ساعة|الوقت|وقت|تذكير|reminder|at)?\s*(\d{1,2})(?::(\d{2}))?\s*(صباحًا|صباحا|ص|مساءً|مساءا|مساء|م|am|pm)""",
        RegexOption.IGNORE_CASE
    )
    private val dayMonthRegex = Regex(
        """(?:يوم|تاريخ(?:\s*الاستحقاق)?|استحقاق|due(?:\s*date)?)?\s*[:\-]?\s*(\d{1,2})\s+(${arabicMonths.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }})""",
        RegexOption.IGNORE_CASE
    )
    private val monthDayRegex = Regex(
        """(${arabicMonths.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }})\s+(\d{1,2})""",
        RegexOption.IGNORE_CASE
    )
    private val slashDateRegex = Regex("""(\d{1,4})[/\-](\d{1,2})[/\-](\d{1,4})""")
    private val dayOnlyRegex = Regex("""(?:تاريخ\s*الاستحقاق|الاستحقاق|استحقاق|يوم)\s*[:\-]?\s*(\d{1,2})(?!\s*\d)""")

    fun parseSnapshot(
        snapshot: MsToDoRawSnapshot,
        existingProperties: List<PropertyEntity> = emptyList(),
        existingUnits: List<UnitEntity> = emptyList(),
        existingTenants: List<TenantEntity> = emptyList(),
        existingExpenses: List<ExpenseEntity> = emptyList(),
        existingTasks: List<TaskEventEntity> = emptyList(),
        existingLeaseGroups: List<LeaseGroupEntity> = emptyList(),
        existingImportLogs: List<ImportItemLogEntity> = emptyList(),
        existingPayments: List<PaymentEntity> = emptyList()
    ): MsToDoPreviewState {
        val logByKey = existingImportLogs.associateBy { it.sourceKey }
        val nonEmptyBundles = snapshot.lists.filter { it.tasks.isNotEmpty() }

        val groups = nonEmptyBundles.map { bundle ->
            parseListBundle(
                bundle = bundle,
                existingProperties = existingProperties,
                existingUnits = existingUnits,
                existingTenants = existingTenants,
                existingExpenses = existingExpenses,
                existingTasks = existingTasks,
                existingLeaseGroups = existingLeaseGroups,
                existingLogByKey = logByKey,
                existingPayments = existingPayments
            )
        }

        // Detect similar list names among fetched groups or against existing properties
        val enrichedGroups = annotateSimilarListWarnings(groups, existingProperties)
        val unitSummaries = enrichedGroups.flatMap { it.unitSummaries }
        val tasksAudit = MsToDoContextualAggregator.buildActiveTasksCountAudit(enrichedGroups)
        val reviewQueue = enrichedGroups.flatMap { it.reviewItems }.distinctBy { it.id }

        return MsToDoPreviewState(
            accountEmail = snapshot.user.email,
            accountName = snapshot.user.displayName,
            propertyGroups = enrichedGroups,
            totalRawLists = snapshot.lists.size,
            totalRawTasks = snapshot.totalTasksCount,
            contextualUnitSummaries = unitSummaries,
            tasksCountAudit = tasksAudit,
            reviewQueue = reviewQueue
        )
    }

    fun parseListBundle(
        bundle: MsToDoRawListBundle,
        existingProperties: List<PropertyEntity> = emptyList(),
        existingUnits: List<UnitEntity> = emptyList(),
        existingTenants: List<TenantEntity> = emptyList(),
        existingExpenses: List<ExpenseEntity> = emptyList(),
        existingTasks: List<TaskEventEntity> = emptyList(),
        existingLeaseGroups: List<LeaseGroupEntity> = emptyList(),
        existingLogByKey: Map<String, ImportItemLogEntity> = emptyMap(),
        existingPayments: List<PaymentEntity> = emptyList()
    ): DraftPropertyGroup {
        val rawListName = bundle.list.displayName.trim().ifBlank { "قائمة بدون عنوان" }
        val initialClassification = classifyList(bundle)

        // الخطوة 1 و2: تحليل اسم القائمة لتحديد العقار والوحدة الموروثة (إن وُجدت)
        val listContext = MsToDoContextualAggregator.analyzeListName(
            rawListName = rawListName,
            listClassification = initialClassification,
            tasks = bundle.tasks
        )
        val resolvedPropertyTitle = if (listContext.isSingleUnitList && listContext.parsedPropertyName.isNotBlank()) {
            listContext.parsedPropertyName
        } else {
            rawListName
        }
        val normPropName = LeadAndTenantDedupHelper.normalizeArabicComparable(resolvedPropertyTitle)
        val normRawListName = LeadAndTenantDedupHelper.normalizeArabicComparable(rawListName)
        val matchedProperty = existingProperties.find { it.sourceListId == bundle.list.id }
            ?: existingProperties.find {
                val n = LeadAndTenantDedupHelper.normalizeArabicComparable(it.name)
                (normPropName.isNotBlank() && n == normPropName) ||
                    (normRawListName.isNotBlank() && n == normRawListName)
            }

        val unitsForMatchedProp = if (matchedProperty != null) {
            existingUnits.filter { it.propertyId == matchedProperty.id }
        } else {
            emptyList()
        }

        // الخطوة 3 و4 و5: تحليل كل مهمة وملاحظاتها ومرفقاتها ضمن سياق القائمة
        val seenTaskSignatures = mutableSetOf<String>()
        val seenReviewIds = mutableSetOf<String>()
        val taskReviewItems = mutableListOf<ReviewDataItem>()
        val enrichedItems = bundle.tasks.map { task ->
            val baseItem = parseTask(
                task = task,
                listClassification = initialClassification,
                existingUnitsInProperty = unitsForMatchedProp,
                existingTenants = existingTenants,
                existingExpenses = existingExpenses,
                existingTasks = existingTasks,
                existingLeaseGroups = existingLeaseGroups,
                existingLogByKey = existingLogByKey,
                existingPayments = existingPayments,
                listContext = listContext
            )
            val lifecycle = MsToDoContextualAggregator.resolveTaskLifecycleState(task, seenTaskSignatures)
            val (enriched, reviews) = MsToDoContextualAggregator.enrichTaskContextually(
                rawTask = task,
                draftItem = baseItem,
                listContext = listContext,
                lifecycleState = lifecycle,
                seenGroupReviewIds = seenReviewIds
            )
            taskReviewItems.addAll(reviews)
            enriched
        }

        // Refine NEEDS_REVIEW list classification if multiple items clearly describe units/rents
        val listClassification = if (initialClassification == MsListClassification.NEEDS_REVIEW &&
            enrichedItems.count { it.recordKind == MsTaskRecordKind.UNIT_RENT_RECORD } >= 1
        ) {
            MsListClassification.PROPERTY
        } else {
            initialClassification
        }

        // الخطوة 6 و7 و8: تجميع ملخص السياق الموحد وعزل البيانات الغامضة/المتعارضة
        val (unitSummaries, groupReviews, finalItems) = MsToDoContextualAggregator.buildGroupContextualSummary(
            bundle = bundle,
            propertyName = resolvedPropertyTitle,
            listContext = listContext,
            items = enrichedItems,
            taskReviewItems = taskReviewItems
        )

        val listHash = computeListContentHash(bundle.list, listClassification)
        val propKey = "list:${bundle.list.id}"
        val prevPropLog = existingLogByKey[propKey]

        val (propSyncAction, propManualConflict) = when {
            !listClassification.createsPropertyRecord -> {
                val action = SyncItemAction.CREATE_NEW
                action to false
            }
            prevPropLog != null && prevPropLog.contentHash == listHash && matchedProperty != null -> {
                SyncItemAction.SKIP_UNCHANGED_DUPLICATE to false
            }
            prevPropLog != null && prevPropLog.contentHash != listHash && matchedProperty != null -> {
                if (matchedProperty.isManuallyEdited) {
                    SyncItemAction.KEEP_LOCAL_SKIP_UPDATE to true
                } else {
                    SyncItemAction.UPDATE_FROM_MICROSOFT to false
                }
            }
            matchedProperty != null -> SyncItemAction.MERGE_EXISTING to false
            else -> SyncItemAction.CREATE_NEW to false
        }

        val conflictChoice = when {
            matchedProperty != null && propSyncAction == SyncItemAction.KEEP_LOCAL_SKIP_UPDATE -> ConflictResolutionChoice.SKIP
            matchedProperty != null -> ConflictResolutionChoice.MERGE_EXISTING
            else -> ConflictResolutionChoice.CREATE_NEW
        }

        return DraftPropertyGroup(
            sourceListId = bundle.list.id,
            propertyName = resolvedPropertyTitle,
            propertyType = inferPropertyType(resolvedPropertyTitle),
            listClassification = listClassification,
            matchedExistingPropertyId = matchedProperty?.id,
            matchedExistingPropertyName = matchedProperty?.name,
            conflictChoice = conflictChoice,
            syncAction = propSyncAction,
            isLocalManuallyEditedConflict = propManualConflict,
            listContentHash = listHash,
            includeInImport = true,
            items = finalItems,
            listContext = listContext,
            unitSummaries = unitSummaries,
            reviewItems = groupReviews
        )
    }

    internal fun classifyList(bundle: MsToDoRawListBundle): MsListClassification {
        val rawName = Formatters.toLatinDigits(bundle.list.displayName).trim()
        val normName = LeadAndTenantDedupHelper.normalizeArabicComparable(rawName)
        val wellknown = bundle.list.wellknownListName.lowercase()

        if (wellknown == "defaultlist" || wellknown == "flaggedemails" ||
            normName in setOf(
                "tasks", "my day", "important", "planned", "to do", "todo",
                "المهام", "مهام", "مهامي", "عامة", "مهام عامه", "ملاحظات", "متابعات",
                "متابعه", "شخصي", "شخصيه", "تذكيرات", "قائمه عامه", "عام"
            )
        ) {
            return MsListClassification.GENERAL_TASKS
        }

        val maintKeywords = listOf(
            "صيانه", "مصاريف", "مصروف", "فواتير", "فاتوره", "مشتريات", "اصلاح",
            "maintenance", "expense", "expenses", "repairs", "bills", "utilities"
        )
        if (maintKeywords.any { normName.contains(it) }) {
            return MsListClassification.MAINTENANCE_AND_EXPENSES
        }

        val buildingKeywords = listOf(
            "مبني", "مجمع", "برج", "بلازا", "سوق", "تجاري", "عماره", "عمارات",
            "building", "complex", "tower", "compound", "plaza", "mall"
        )
        if (buildingKeywords.any { normName.contains(it) }) {
            return if (normName.contains("مبني") || normName.contains("مجمع") || normName.contains("برج") || normName.contains("building") || normName.contains("complex")) {
                MsListClassification.BUILDING
            } else {
                MsListClassification.PROPERTY
            }
        }

        val propertyKeywords = listOf(
            "عقار", "فيلا", "فلل", "شقق", "شقه", "محل", "محلات", "مكتب", "مكاتب",
            "ارض", "استراحه", "مستودع", "property", "estate", "villa", "apartments"
        )
        if (propertyKeywords.any { normName.contains(it) }) {
            return MsListClassification.PROPERTY
        }

        // Check task evidence: only promote to PROPERTY if tasks unambiguously describe apartments/rents
        val unitRentTasksCount = bundle.tasks.count { t ->
            val title = Formatters.toLatinDigits(t.title)
            val body = Formatters.toLatinDigits(t.bodyContent)
            val units = extractUnitNumbers(title, body)
            val (rent, _) = extractConfirmedRentAndCurrency(title, body)
            units.isNotEmpty() && (rent != null && rent > 0.0)
        }
        if (unitRentTasksCount > 0 && unitRentTasksCount * 2 >= bundle.tasks.size) {
            return MsListClassification.PROPERTY
        }

        val genericHints = listOf("قائمه", "متابعه", "يوميه", "اعمال", "اداره", "list", "follow", "notes", "work")
        if (genericHints.any { normName.contains(it) }) {
            return MsListClassification.GENERAL_TASKS
        }

        return MsListClassification.NEEDS_REVIEW
    }

    fun parseTask(
        task: MsTodoTask,
        listClassification: MsListClassification = MsListClassification.PROPERTY,
        existingUnitsInProperty: List<UnitEntity> = emptyList(),
        existingTenants: List<TenantEntity> = emptyList(),
        existingExpenses: List<ExpenseEntity> = emptyList(),
        existingTasks: List<TaskEventEntity> = emptyList(),
        existingLeaseGroups: List<LeaseGroupEntity> = emptyList(),
        existingLogByKey: Map<String, ImportItemLogEntity> = emptyMap(),
        existingPayments: List<PaymentEntity> = emptyList(),
        listContext: ContextualInferenceMetadata? = null
    ): DraftTaskLeaseItem {
        val titleLatin = Formatters.toLatinDigits(task.title).trim()
        val bodyLatin = Formatters.toLatinDigits(task.bodyContent).trim()
        val combinedText = "$titleLatin\n$bodyLatin"
        val normCombined = LeadAndTenantDedupHelper.normalizeArabicComparable(combinedText)

        val explicitUnitNumbers = extractUnitNumbers(titleLatin, bodyLatin)
        val canInheritListUnit = explicitUnitNumbers.isEmpty() &&
            listContext != null &&
            listContext.isSingleUnitList &&
            !listContext.isMultiUnitBuildingList &&
            listContext.parsedUnitName.isNotBlank() &&
            !looksLikePureNoteOrInfo(titleLatin, bodyLatin)
        val unitNumbers = if (canInheritListUnit) {
            listOf(listContext!!.parsedUnitName)
        } else {
            explicitUnitNumbers
        }
        val (confirmedRent, currencyCode) = extractConfirmedRentAndCurrency(titleLatin, bodyLatin)
        val paymentCycle = extractPaymentCycle(combinedText, task)
        val (dueDay, dueMonth, explicitDateMillis) = extractDueSchedule(combinedText, task)
        val (remHour, remMinute) = extractReminderTime(combinedText, task)
        val explicitEjar = extractEjarNumber(combinedText)
        val hasPaymentProof = hasExplicitPaymentProof(combinedText)
        val dueDateMillis = explicitDateMillis ?: parseIsoDateMillis(task.dueDateIso)
        val isOverdue = checkIsOverdue(combinedText, dueDateMillis, hasPaymentProof)

        val isReminderActionText = looksLikeActionTaskOrReminder(titleLatin, bodyLatin, dueDateMillis != null || remHour != null)
        val hasExplicitExpenseKeyword = Regex(
            """(?:فاتورة|فواتير|مصروف|مصاريف|مشتريات|تكلفة|سداد\s*صيانة|invoice|expense|cost|receipt)""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(combinedText)
        val confirmedExpenseCandidate = if (
            listClassification == MsListClassification.MAINTENANCE_AND_EXPENSES ||
            strongMaintenanceRegex.containsMatchIn(combinedText) ||
            hasExplicitExpenseKeyword
        ) {
            extractConfirmedExpenseAmount(combinedText)
        } else null
        val isMaintText = looksLikeMaintenanceOrExpense(
            combinedText = combinedText,
            listClassification = listClassification,
            isReminderActionText = isReminderActionText,
            confirmedExpenseAmount = confirmedExpenseCandidate
        )
        val expenseAmount = if (isMaintText) confirmedExpenseCandidate else null
        val isAttachmentOnlyText = looksLikeAttachmentOnly(titleLatin, bodyLatin, task.attachments.isNotEmpty())
        val isVagueEstimate = hasVagueNumberQualifier(normCombined)
        val isActionCallbackInGeneralList = listClassification == MsListClassification.GENERAL_TASKS &&
            isReminderActionText &&
            confirmedRent == null &&
            unitNumbers.isEmpty() &&
            !hasExplicitNamedRoleLine(bodyLatin)

        val people = if (isActionCallbackInGeneralList) {
            emptyList()
        } else {
            extractPeople(
                body = bodyLatin,
                title = titleLatin,
                allowTitleDashFallback = unitNumbers.isNotEmpty() || confirmedRent != null,
                existingTenants = existingTenants
            )
        }
        val attachments = extractAttachments(task)
        val extraLinks = extractNonWhatsappDocumentLinks(bodyLatin, task.linkedResources)

        val matchedUnitIds = mutableMapOf<String, Long>()
        for (unitNum in unitNumbers) {
            val match = findMatchingUnit(unitNum, existingUnitsInProperty)
            if (match != null) {
                matchedUnitIds[unitNum] = match.id
            }
        }

        val hasLeaseKeywordEvidence = listOf(
            "ايجار", "إيجار", "اجار", "عقد ايجار", "حامل العقد", "دوره السداد",
            "دورة السداد", "استحقاق الايجار", "الدفعة", "rent", "lease", "ejar"
        ).any { normCombined.contains(LeadAndTenantDedupHelper.normalizeArabicComparable(it)) }

        val hasConfirmedLease = unitNumbers.isNotEmpty() &&
            confirmedRent != null && confirmedRent > 0.0 &&
            (hasLeaseKeywordEvidence || people.any {
                it.role == UnitPersonRole.TENANT || it.role == UnitPersonRole.CONTRACT_HOLDER
            })

        // Determine MsTaskRecordKind accurately — never misclassify tasks, notes, contacts, or maintenance as leased units
        val recordKind: MsTaskRecordKind = when {
            isVagueEstimate && !hasConfirmedLease -> MsTaskRecordKind.NEEDS_REVIEW
            isMaintText && !hasConfirmedLease -> MsTaskRecordKind.MAINTENANCE_EXPENSE
            isAttachmentOnlyText && unitNumbers.isEmpty() && confirmedRent == null -> MsTaskRecordKind.ATTACHMENT_ONLY
            unitNumbers.isNotEmpty() && (confirmedRent != null || hasLeaseKeywordEvidence) ->
                MsTaskRecordKind.UNIT_RENT_RECORD
            looksLikePureNoteOrInfo(titleLatin, bodyLatin) &&
                unitNumbers.isEmpty() &&
                confirmedRent == null &&
                people.none { it.role != UnitPersonRole.CONTACT_PERSON || it.primaryPhone.isNotBlank() } ->
                MsTaskRecordKind.NOTE_OR_INFO
            isActionCallbackInGeneralList -> {
                if (isTooAmbiguousToAutoClassify(titleLatin, bodyLatin, task)) {
                    MsTaskRecordKind.NEEDS_REVIEW
                } else {
                    MsTaskRecordKind.TASK_REMINDER
                }
            }
            people.isNotEmpty() && confirmedRent == null && !isMaintText ->
                MsTaskRecordKind.PERSON_CONTACT
            listClassification == MsListClassification.GENERAL_TASKS || isReminderActionText -> {
                if (isTooAmbiguousToAutoClassify(titleLatin, bodyLatin, task)) {
                    MsTaskRecordKind.NEEDS_REVIEW
                } else {
                    MsTaskRecordKind.TASK_REMINDER
                }
            }
            looksLikePureNoteOrInfo(titleLatin, bodyLatin) -> MsTaskRecordKind.NOTE_OR_INFO
            unitNumbers.isEmpty() && confirmedRent == null && people.isEmpty() && attachments.isEmpty() ->
                MsTaskRecordKind.NEEDS_REVIEW
            else -> MsTaskRecordKind.NEEDS_REVIEW
        }

        val reasonsAr = mutableListOf<String>()
        val reasonsEn = mutableListOf<String>()
        when (recordKind) {
            MsTaskRecordKind.UNIT_RENT_RECORD -> {
                if (unitNumbers.isEmpty()) {
                    reasonsAr.add("لم يُحدّد رقم الوحدة بوضوح في العنوان")
                    reasonsEn.add("Unit number could not be clearly identified in task title")
                }
                if (confirmedRent == null || confirmedRent <= 0.0) {
                    reasonsAr.add("قيمة الإيجار غير مؤكدة أو تساوي صفراً")
                    reasonsEn.add("Rent amount is unconfirmed or zero")
                }
                if (people.isEmpty()) {
                    reasonsAr.add("لم يتم التعرف على اسم مستأجر أو جهة تواصل")
                    reasonsEn.add("No tenant or contact person identified")
                } else if (people.none { it.primaryPhone.isNotBlank() || it.whatsappLink.isNotBlank() }) {
                    reasonsAr.add("لم يُعثر على رقم جوال أو رابط واتساب للأشخاص المذكورين")
                    reasonsEn.add("No phone number or WhatsApp link found for extracted people")
                }
                if (dueDay == null && dueDateMillis == null) {
                    reasonsAr.add("تاريخ أو يوم الاستحقاق غير محدد بوضوح")
                    reasonsEn.add("Due day or due date is unclear")
                }
            }
            MsTaskRecordKind.NEEDS_REVIEW -> {
                if (isVagueEstimate) {
                    reasonsAr.add("البيانات تحتوي على رقم تقديري أو غير مؤكد")
                    reasonsEn.add("Task contains an estimated or unconfirmed amount")
                }
                if (unitNumbers.isEmpty()) {
                    reasonsAr.add("النوع غير مؤكد (لم يُذكر رقم وحدة أو عقد أو صيانة واضحة)")
                    reasonsEn.add("Record type is ambiguous (no explicit unit, lease, or maintenance details)")
                }
            }
            MsTaskRecordKind.MAINTENANCE_EXPENSE -> {
                if (expenseAmount == null) {
                    reasonsAr.add("سيُحفظ كمتابعة صيانة دون مبلغ مالي حتى تتوفر قيمة فاتورة مؤكدة")
                    reasonsEn.add("Will import as a maintenance task without expense amount until invoice total is confirmed")
                }
            }
            else -> Unit
        }

        val isNeedsReview = recordKind == MsTaskRecordKind.NEEDS_REVIEW ||
            (recordKind == MsTaskRecordKind.UNIT_RENT_RECORD &&
                (unitNumbers.isEmpty() || confirmedRent == null || confirmedRent <= 0.0 || people.isEmpty()))

        val taskHash = computeTaskContentHash(task)
        val taskKey = "task:${task.listId}:${task.id}"
        val prevLog = existingLogByKey[taskKey]

        // Locate any existing local entity by sourceKey or normalized match to determine incremental sync action
        val matchedLease = existingLeaseGroups.find { it.sourceTaskId == task.id && it.sourceListId == task.listId }
            ?: prevLog?.targetEntityId?.let { id -> existingLeaseGroups.find { it.id == id } }
        val matchedUnitByTask = existingUnitsInProperty.find { it.sourceTaskId == task.id && it.sourceListId == task.listId }
        val matchedTaskEvent = existingTasks.find {
            (it.sourceTaskId == task.id && it.sourceListId == task.listId) ||
                LeadAndTenantDedupHelper.normalizeArabicComparable(it.title) == LeadAndTenantDedupHelper.normalizeArabicComparable(task.title)
        }
        val matchedExpense = existingExpenses.find {
            (it.sourceTaskId == task.id && it.sourceListId == task.listId) ||
                (expenseAmount != null && kotlin.math.abs(it.amount - expenseAmount) < 0.01 &&
                    LeadAndTenantDedupHelper.normalizeArabicComparable(it.title) == LeadAndTenantDedupHelper.normalizeArabicComparable(task.title))
        }
        val matchedUnitByIdsList = matchedUnitIds.values.mapNotNull { id ->
            existingUnitsInProperty.find { it.id == id }
        }
        val matchedPayment = existingPayments.find {
            it.sourceTaskId == task.id && it.sourceListId == task.listId
        }
        val matchedManualTenant = people.mapNotNull { p ->
            p.matchedExistingTenantId?.let { id -> existingTenants.find { it.id == id } }
        }.firstOrNull()

        val anyManuallyEdited = (listOfNotNull(
            matchedLease?.isManuallyEdited,
            matchedUnitByTask?.isManuallyEdited,
            matchedTaskEvent?.isManuallyEdited,
            matchedExpense?.isManuallyEdited,
            matchedPayment?.isManuallyEdited,
            matchedManualTenant?.isManuallyEdited
        ) + matchedUnitByIdsList.map { it.isManuallyEdited }).any { it }

        val anyMatchedExisting = matchedLease != null ||
            matchedUnitByTask != null ||
            matchedUnitIds.isNotEmpty() ||
            matchedTaskEvent != null ||
            matchedExpense != null ||
            matchedPayment != null ||
            people.any { it.matchedExistingTenantId != null }

        val (syncAction, isManualConflict, isUnchanged) = when {
            prevLog != null && prevLog.contentHash == taskHash &&
                (prevLog.status == "IMPORTED" || prevLog.status == "UPDATED" || prevLog.status == "SKIPPED") ->
                Triple(SyncItemAction.SKIP_UNCHANGED_DUPLICATE, false, true)
            prevLog != null && prevLog.contentHash.isNotBlank() && prevLog.contentHash != taskHash -> {
                if (anyManuallyEdited) {
                    Triple(SyncItemAction.KEEP_LOCAL_SKIP_UPDATE, true, false)
                } else {
                    Triple(SyncItemAction.UPDATE_FROM_MICROSOFT, false, false)
                }
            }
            anyMatchedExisting -> Triple(SyncItemAction.MERGE_EXISTING, false, false)
            else -> Triple(SyncItemAction.CREATE_NEW, false, false)
        }

        val (conflictTargetId, conflictTargetLabel, conflictAr, conflictEn) = when {
            isManualConflict -> Quad(
                matchedLease?.id ?: matchedUnitByTask?.id ?: matchedExpense?.id ?: matchedPayment?.id ?: matchedTaskEvent?.id ?: matchedManualTenant?.id,
                task.title,
                "تم تعديل هذا السجل محلياً في عقار بلس وتغيّر أيضاً في Microsoft To Do؛ لم يتم الكتابة فوق تعديلاتك تلقائياً.",
                "Modified locally in Aqar Plus and also updated in Microsoft To Do; local edits are protected until you choose."
            )
            matchedTaskEvent != null && recordKind == MsTaskRecordKind.TASK_REMINDER -> Quad(
                matchedTaskEvent.id,
                matchedTaskEvent.title,
                "يتطابق مع مهمة موجودة حالياً: ${matchedTaskEvent.title}",
                "Matches existing task: ${matchedTaskEvent.title}"
            )
            matchedExpense != null && recordKind == MsTaskRecordKind.MAINTENANCE_EXPENSE -> Quad(
                matchedExpense.id,
                matchedExpense.title,
                "يتطابق مع مصروف مسجل مسبقاً: ${matchedExpense.title}",
                "Matches existing expense: ${matchedExpense.title}"
            )
            else -> Quad(null, "", "", "")
        }

        return DraftTaskLeaseItem(
            sourceListId = task.listId,
            sourceTaskId = task.id,
            rawTitle = task.title,
            rawBody = task.bodyContent,
            recordKind = recordKind,
            // CRITICAL: NEVER invent a unit name from title.take(24) or "وحدة 1"
            unitNumbers = unitNumbers,
            inheritedUnitFromList = canInheritListUnit,
            rentAmount = if (recordKind == MsTaskRecordKind.UNIT_RENT_RECORD && !isVagueEstimate) confirmedRent else null,
            currencyCode = currencyCode,
            paymentCycle = paymentCycle,
            dueDayOfMonth = dueDay,
            dueMonthOfYear = dueMonth,
            reminderHour = remHour,
            reminderMinute = remMinute,
            explicitEjarContractNumber = explicitEjar,
            hasExplicitPaymentProof = hasPaymentProof,
            hasConfirmedLeaseEvidence = hasConfirmedLease && !isVagueEstimate,
            isExplicitlyOverdue = isOverdue,
            dueDateMillis = dueDateMillis,
            expenseAmount = if (recordKind == MsTaskRecordKind.MAINTENANCE_EXPENSE && !isVagueEstimate) expenseAmount else null,
            expenseTitle = if (recordKind == MsTaskRecordKind.MAINTENANCE_EXPENSE) task.title.trim() else "",
            isTaskCompleted = task.status.equals("completed", ignoreCase = true),
            people = people,
            attachments = attachments,
            extraLinks = extraLinks,
            needsReview = isNeedsReview,
            reviewReasonsAr = reasonsAr,
            reviewReasonsEn = reasonsEn,
            includeInImport = true,
            matchedUnitIds = matchedUnitIds,
            unitConflictChoice = if (matchedUnitIds.isNotEmpty()) {
                ConflictResolutionChoice.MERGE_EXISTING
            } else {
                ConflictResolutionChoice.CREATE_NEW
            },
            contentHash = taskHash,
            syncAction = syncAction,
            isLocalManuallyEditedConflict = isManualConflict,
            isUnchangedFromPreviousSync = isUnchanged,
            matchedExistingTargetId = conflictTargetId,
            matchedExistingTargetLabel = conflictTargetLabel,
            conflictReasonAr = conflictAr,
            conflictReasonEn = conflictEn,
            notes = bodyLatin
        )
    }

    private fun annotateSimilarListWarnings(
        groups: List<DraftPropertyGroup>,
        existingProperties: List<PropertyEntity>
    ): List<DraftPropertyGroup> {
        val seenNormToName = linkedMapOf<String, String>()
        existingProperties.forEach { prop ->
            val key = LeadAndTenantDedupHelper.normalizeArabicComparable(prop.name)
            if (key.isNotBlank()) seenNormToName[key] = prop.name
        }

        return groups.mapIndexed { index, group ->
            val normSelf = LeadAndTenantDedupHelper.normalizeArabicComparable(group.propertyName)
            val similarOtherGroup = groups.firstOrNull { other ->
                other.sourceListId != group.sourceListId &&
                    areNamesSimilar(normSelf, LeadAndTenantDedupHelper.normalizeArabicComparable(other.propertyName))
            }
            val similarExisting = if (group.matchedExistingPropertyId == null) {
                existingProperties.firstOrNull { prop ->
                    areNamesSimilar(normSelf, LeadAndTenantDedupHelper.normalizeArabicComparable(prop.name))
                }
            } else null

            val warnAr = when {
                similarOtherGroup != null -> "اسم القائمة مشابه لقائمة أخرى: «${similarOtherGroup.propertyName}»"
                similarExisting != null -> "اسم القائمة مشابه لعقار موجود محلياً: «${similarExisting.name}»"
                else -> ""
            }
            val warnEn = when {
                similarOtherGroup != null -> "List name is similar to another list: \"${similarOtherGroup.propertyName}\""
                similarExisting != null -> "List name is similar to existing property: \"${similarExisting.name}\""
                else -> ""
            }
            group.copy(
                similarListWarningAr = warnAr,
                similarListWarningEn = warnEn
            )
        }
    }

    internal fun areNamesSimilar(normA: String, normB: String): Boolean {
        if (normA.isBlank() || normB.isBlank()) return false
        if (normA == normB) return true
        val strippedA = normA.replace(Regex("""^(عماره|عقار|مبني|فيلا|قائمه)\s+"""), "").trim()
        val strippedB = normB.replace(Regex("""^(عماره|عقار|مبني|فيلا|قائمه)\s+"""), "").trim()
        if (strippedA.length >= 3 && strippedA == strippedB) return true
        if (strippedA.length >= 4 && strippedB.length >= 4 &&
            (strippedA.contains(strippedB) || strippedB.contains(strippedA))
        ) {
            return true
        }
        return false
    }

    internal fun inferPropertyType(name: String): PropertyType {
        val lower = name.lowercase()
        return when {
            lower.contains("فيلا") || lower.contains("فلل") || lower.contains("villa") -> PropertyType.VILLA_COMPLEX
            lower.contains("تجاري") || lower.contains("معرض") || lower.contains("بلازا") ||
                lower.contains("سوق") || lower.contains("مكاتب") || lower.contains("commercial") -> PropertyType.COMMERCIAL
            lower.contains("مختلط") || lower.contains("سكني تجاري") || lower.contains("mixed") -> PropertyType.MIXED
            else -> PropertyType.APARTMENT_BUILDING
        }
    }

    internal fun extractUnitNumbers(title: String, body: String): List<String> {
        val found = linkedSetOf<String>()
        val candidates = listOf(title, body.lineSequence().take(2).joinToString(" "))
        for (source in candidates) {
            val match = multiUnitRegex.find(source)
            if (match != null) {
                val rawPrefix = match.value.substringBefore(match.groupValues[1]).trim().lowercase()
                val labelPrefix = when {
                    rawPrefix.contains("فيلا") || rawPrefix.contains("فلل") || rawPrefix.contains("villa") -> "فيلا"
                    rawPrefix.contains("محل") || rawPrefix.contains("محلات") || rawPrefix.contains("shop") -> "محل"
                    rawPrefix.contains("مكتب") || rawPrefix.contains("مكاتب") || rawPrefix.contains("office") -> "مكتب"
                    rawPrefix.contains("غرف") -> "غرفة"
                    rawPrefix.contains("شقة") || rawPrefix.contains("شقق") || rawPrefix.contains("apt") || rawPrefix.contains("apartment") -> "شقة"
                    else -> "وحدة"
                }
                val nums = match.groupValues[1]
                    .split(Regex("""\s*(?:و|&|,|،|/|\+)\s*"""))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && it.all(Char::isDigit) }
                for (num in nums) {
                    found.add("$labelPrefix $num")
                }
                if (found.isNotEmpty()) return found.toList()
            }
        }
        val simpleMatch = simpleNumberPrefixUnitRegex.find(title)
        if (simpleMatch != null) {
            val nums = simpleMatch.groupValues[1]
                .split(Regex("""\s*(?:و|&|,|،)\s*"""))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            found.addAll(nums)
        }
        return found.toList()
    }

    private fun hasVagueNumberQualifier(normText: String): Boolean =
        vagueNumberQualifiers.any { normText.contains(LeadAndTenantDedupHelper.normalizeArabicComparable(it)) }

    private fun stripPhoneAndNonFinanceLines(text: String): String {
        return text.lines()
            .filterNot { line ->
                val norm = LeadAndTenantDedupHelper.normalizeArabicComparable(line)
                nonFinanceIdPrefixes.any { pref ->
                    norm.startsWith(LeadAndTenantDedupHelper.normalizeArabicComparable(pref))
                }
            }
            .joinToString("\n")
    }

    internal fun extractConfirmedRentAndCurrency(title: String, body: String): Pair<Double?, String> {
        val cleaned = urlRegex.replace(stripPhoneAndNonFinanceLines("$title\n$body"), " ")
        val currencyCode = detectCurrencyCode(cleaned)

        val normCleaned = LeadAndTenantDedupHelper.normalizeArabicComparable(cleaned)
        if (hasVagueNumberQualifier(normCleaned)) {
            return null to currencyCode
        }

        val keywordMatch = rentKeywordRegex.find(cleaned)
        if (keywordMatch != null) {
            val parsed = keywordMatch.groupValues[1].replace(",", "").toDoubleOrNull()
            if (parsed != null && parsed in 10.0..50_000_000.0 && !looksLikePhoneOrIdDigits(keywordMatch.groupValues[1])) {
                return parsed to currencyCode
            }
        }

        val nonRentFeeLineRegex = Regex(
            """(?:تأمين|التأمين|تامين|سعي|وساطة|عمولة|إلغاء|الغاء|جزائي|مديونية|متأخرات|ذمة|deposit|brokerage|commission|cancellation|penalty|debt|arrears)""",
            RegexOption.IGNORE_CASE
        )
        val rentSafeText = cleaned.lines()
            .filterNot { nonRentFeeLineRegex.containsMatchIn(it) }
            .joinToString("\n")
        if (!looksLikeMaintenanceOrExpense(rentSafeText, MsListClassification.PROPERTY, isReminderActionText = false, confirmedExpenseAmount = null)) {
            val currMatch = currencyNumberRegex.find(rentSafeText)
            if (currMatch != null) {
                val parsed = currMatch.groupValues[1].replace(",", "").toDoubleOrNull()
                if (parsed != null && parsed in 10.0..50_000_000.0 && !looksLikePhoneOrIdDigits(currMatch.groupValues[1])) {
                    return parsed to currencyCode
                }
            }
        }
        return null to currencyCode
    }

    private fun extractConfirmedExpenseAmount(text: String): Double? {
        val cleaned = urlRegex.replace(stripPhoneAndNonFinanceLines(text), " ")
        if (hasVagueNumberQualifier(LeadAndTenantDedupHelper.normalizeArabicComparable(cleaned))) return null
        val currMatch = currencyNumberRegex.find(cleaned)
        if (currMatch != null) {
            val parsed = currMatch.groupValues[1].replace(",", "").toDoubleOrNull()
            if (parsed != null && parsed > 0.0 && !looksLikePhoneOrIdDigits(currMatch.groupValues[1])) {
                return parsed
            }
        }
        val explicitCost = Regex(
            """(?:تكلفة|مبلغ|فاتورة|قيمة|سعر|cost|total|amount|invoice)\s*[:\-]?\s*(\d{1,7}(?:[.,]\d{1,2})?)""",
            RegexOption.IGNORE_CASE
        ).find(cleaned)
        val parsed = explicitCost?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
        return if (parsed != null && parsed > 0.0 && !looksLikePhoneOrIdDigits(parsed.toLong().toString())) parsed else null
    }

    private fun looksLikePhoneOrIdDigits(rawDigits: String): Boolean {
        val digits = rawDigits.filter { it.isDigit() }
        return digits.length >= 8 && (digits.startsWith("05") || digits.startsWith("966") || digits.startsWith("1") || digits.startsWith("2"))
    }

    private fun looksLikeMaintenanceOrExpense(
        combinedText: String,
        listClassification: MsListClassification,
        isReminderActionText: Boolean,
        confirmedExpenseAmount: Double?
    ): Boolean {
        if (listClassification == MsListClassification.MAINTENANCE_AND_EXPENSES) return true
        if (strongMaintenanceRegex.containsMatchIn(combinedText)) {
            if (listClassification == MsListClassification.GENERAL_TASKS && isReminderActionText && confirmedExpenseAmount == null) {
                val hasRepairOrBill = Regex("""(?:صيانة|تصليح|إصلاح|اصلاح|عطل|فاتورة|فواتير|مصروف|مصاريف|سباكة|repair|invoice|expense|maintenance)""", RegexOption.IGNORE_CASE).containsMatchIn(combinedText)
                return hasRepairOrBill
            }
            return true
        }
        if (minorUpkeepRegex.containsMatchIn(combinedText)) {
            return confirmedExpenseAmount != null && confirmedExpenseAmount > 0.0
        }
        return false
    }

    private fun looksLikeAttachmentOnly(title: String, body: String, hasAttachments: Boolean): Boolean {
        if (!hasAttachments) return false
        val normTitle = LeadAndTenantDedupHelper.normalizeArabicComparable(title)
        val normBody = LeadAndTenantDedupHelper.normalizeArabicComparable(body)
        val attWords = listOf("مرفق", "ملف", "صوره", "هويه", "عقد", "مستند", "attachment", "file", "document", "scan")
        return body.isBlank() || (attWords.any { normTitle.contains(it) } && normBody.length < 25)
    }

    private fun looksLikeActionTaskOrReminder(title: String, body: String, hasScheduleOrReminder: Boolean): Boolean {
        val norm = LeadAndTenantDedupHelper.normalizeArabicComparable("$title $body")
        val actionVerbs = listOf(
            "اتصال", "مراجعه", "متابعه", "تجديد", "زياره", "فحص", "موعد", "معاينه",
            "تسليم", "استلام", "ارسال", "تذكير", "تحصيل", "توقيع",
            "call", "follow up", "renew", "visit", "inspect", "remind", "meeting", "schedule"
        )
        return actionVerbs.any { norm.contains(it) } || hasScheduleOrReminder
    }

    private fun looksLikePureNoteOrInfo(title: String, body: String): Boolean {
        val norm = LeadAndTenantDedupHelper.normalizeArabicComparable("$title $body")
        return norm.startsWith("ملاحظه") || norm.startsWith("تنبيه") || norm.startsWith("معلومه") || norm.startsWith("note")
    }

    private fun isTooAmbiguousToAutoClassify(title: String, body: String, task: MsTodoTask): Boolean {
        val trimmedTitle = title.trim()
        val normTitle = LeadAndTenantDedupHelper.normalizeArabicComparable(trimmedTitle)
        if (normTitle in setOf("متابعه عامه دون تفاصيل", "مهمه ناقصه", "غير محدد", "متابعه", "review")) {
            return true
        }
        return trimmedTitle.length <= 3 && body.isBlank() && task.dueDateIso.isBlank()
    }

    private fun detectCurrencyCode(text: String): String {
        val lower = text.lowercase()
        return when {
            lower.contains("درهم") || lower.contains("aed") -> "AED"
            lower.contains("دينار كويتي") || lower.contains("kwd") -> "KWD"
            lower.contains("ريال قطري") || lower.contains("qar") -> "QAR"
            lower.contains("ريال عماني") || lower.contains("omr") -> "OMR"
            lower.contains("دولار") || lower.contains("usd") || lower.contains("$") -> "USD"
            lower.contains("يورو") || lower.contains("eur") || lower.contains("€") -> "EUR"
            else -> "SAR"
        }
    }

    internal fun extractPaymentCycle(text: String, task: MsTodoTask): PaymentCycle {
        val lower = text.lowercase()
        return when {
            lower.contains("نصف سنوي") || lower.contains("نصف سنوية") ||
                lower.contains("كل 6 شهور") || lower.contains("كل 6 اشهر") || lower.contains("كل 6 أشهر") ||
                lower.contains("semi-annual") || lower.contains("semiannual") -> PaymentCycle.SEMI_ANNUALLY
            lower.contains("ربع سنوي") || lower.contains("ربع سنوية") ||
                lower.contains("كل 3 شهور") || lower.contains("كل 3 اشهر") || lower.contains("كل 3 أشهر") ||
                lower.contains("quarterly") -> PaymentCycle.QUARTERLY
            lower.contains("سنوي") || lower.contains("سنوية") ||
                lower.contains("كل سنة") || lower.contains("كل عام") ||
                lower.contains("annual") || lower.contains("yearly") -> PaymentCycle.ANNUALLY
            lower.contains("شهري") || lower.contains("شهريا") || lower.contains("شهرياً") ||
                lower.contains("كل شهر") || lower.contains("monthly") -> PaymentCycle.MONTHLY
            task.recurrencePatternType.equals("yearly", ignoreCase = true) ||
                task.recurrencePatternType.contains("Yearly", ignoreCase = true) -> PaymentCycle.ANNUALLY
            task.recurrencePatternType.equals("monthly", ignoreCase = true) ||
                task.recurrencePatternType.contains("Monthly", ignoreCase = true) -> when (task.recurrenceInterval) {
                3 -> PaymentCycle.QUARTERLY
                6 -> PaymentCycle.SEMI_ANNUALLY
                12 -> PaymentCycle.ANNUALLY
                else -> PaymentCycle.MONTHLY
            }
            else -> PaymentCycle.MONTHLY
        }
    }

    internal fun extractDueSchedule(text: String, task: MsTodoTask): Triple<Int?, Int?, Long?> {
        var day: Int? = task.recurrenceDayOfMonth
        var month: Int? = task.recurrenceMonth
        var millis: Long? = null

        val dm = dayMonthRegex.find(text)
        if (dm != null) {
            val d = dm.groupValues[1].toIntOrNull()
            val m = arabicMonths[dm.groupValues[2].lowercase()]
            if (d != null && d in 1..31 && m != null) {
                day = d
                month = m
                millis = buildCalendarMillis(day = d, month1Based = m)
            }
        } else {
            val md = monthDayRegex.find(text)
            if (md != null) {
                val m = arabicMonths[md.groupValues[1].lowercase()]
                val d = md.groupValues[2].toIntOrNull()
                if (d != null && d in 1..31 && m != null) {
                    day = d
                    month = m
                    millis = buildCalendarMillis(day = d, month1Based = m)
                }
            }
        }

        if (millis == null) {
            val slash = slashDateRegex.find(text)
            if (slash != null) {
                val p1 = slash.groupValues[1].toIntOrNull()
                val p2 = slash.groupValues[2].toIntOrNull()
                val p3 = slash.groupValues[3].toIntOrNull()
                if (p1 != null && p2 != null && p3 != null) {
                    val (y, m, d) = when {
                        p1 > 1900 && p2 in 1..12 && p3 in 1..31 -> Triple(p1, p2, p3)
                        p3 > 1900 && p2 in 1..12 && p1 in 1..31 -> Triple(p3, p2, p1)
                        else -> Triple(null, null, null)
                    }
                    if (y != null && m != null && d != null) {
                        day = d
                        month = m
                        millis = buildCalendarMillis(year = y, month1Based = m, day = d)
                    }
                }
            }
        }

        if (day == null) {
            val dayOnly = dayOnlyRegex.find(text)
            val d = dayOnly?.groupValues?.get(1)?.toIntOrNull()
            if (d != null && d in 1..31) {
                day = d
            }
        }

        if (millis == null && task.dueDateIso.isNotBlank()) {
            millis = parseIsoDateMillis(task.dueDateIso)
            if (millis != null && day == null) {
                val cal = Calendar.getInstance().apply { timeInMillis = millis }
                day = cal.get(Calendar.DAY_OF_MONTH)
                month = month ?: (cal.get(Calendar.MONTH) + 1)
            }
        }

        return Triple(day, month, millis)
    }

    internal fun extractReminderTime(text: String, task: MsTodoTask): Pair<Int?, Int?> {
        val m = arabicTimeRegex.find(text)
        if (m != null) {
            var hour = m.groupValues[1].toIntOrNull()
            val minute = m.groupValues[2].toIntOrNull() ?: 0
            val period = m.groupValues[3].lowercase()
            if (hour != null && hour in 0..23 && minute in 0..59) {
                val isPm = period.startsWith("م") || period == "pm"
                val isAm = period.startsWith("ص") || period == "am"
                if (isPm && hour in 1..11) hour += 12
                if (isAm && hour == 12) hour = 0
                return hour to minute
            }
        }
        if (task.reminderDateTimeIso.contains("T")) {
            val timePart = task.reminderDateTimeIso.substringAfter("T")
            val parts = timePart.split(":")
            val h = parts.getOrNull(0)?.toIntOrNull()
            val min = parts.getOrNull(1)?.toIntOrNull()
            if (h != null && min != null && h in 0..23 && min in 0..59) {
                return h to min
            }
        }
        return null to null
    }

    private fun extractEjarNumber(text: String): String {
        val match = ejarRegex.find(text) ?: return ""
        return match.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }

    private fun hasExplicitPaymentProof(text: String): Boolean {
        return MsToDoContextualAggregator.hasPositivePaymentProof(text)
    }

    private fun checkIsOverdue(text: String, dueDateMillis: Long?, hasPaymentProof: Boolean): Boolean {
        if (hasPaymentProof) return false
        val lower = text.lowercase()
        if (lower.contains("متأخر") || lower.contains("overdue")) return true
        if (dueDateMillis != null) {
            val todayCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return dueDateMillis < todayCal.timeInMillis
        }
        return false
    }

    internal fun extractPeople(
        body: String,
        title: String,
        allowTitleDashFallback: Boolean = true,
        existingTenants: List<TenantEntity> = emptyList()
    ): List<DraftPersonItem> {
        val results = mutableListOf<DraftPersonItem>()
        val normTitle = LeadAndTenantDedupHelper.normalizeArabicComparable(title)
        val titleHasColonRole = title.contains(":") &&
            hasExplicitRoleKeyword(title.lowercase()) &&
            listOf(
                "ملاحظه", "عرض سعر", "اتصال", "تذكير", "متابعه",
                "note", "estimate", "call", "remind", "follow up"
            ).none { normTitle.startsWith(it) }

        val rawLines = buildList {
            if (titleHasColonRole) add(title)
            addAll(
                body.lines()
                    .flatMap {
                        it.split(
                            Regex(
                                """\s*[;|/]\s*(?=(?:المستأجر|حامل العقد|المالك|مالك|مدير السكن|مسؤول الدفع|ساكن|جهة تواصل|tenant|contract|owner|landlord|manager|resident))""",
                                RegexOption.IGNORE_CASE
                            )
                        )
                    }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            )
        }

        val nonPersonLinePrefixes = listOf(
            "تاريخ الاستحقاق", "الاستحقاق", "تذكير", "الإيجار", "الايجار", "إيجار",
            "الدورة", "دورة الدفع", "ملاحظة", "ملاحظات", "عقد إيجار", "رقم عقد", "رقم العقد", "المرفق", "ملف",
            "رقم هوية", "رقم الهوية", "رقم العداد", "عداد", "رقم حساب", "حساب كهرباء", "حساب الكهرباء",
            "حساب مياه", "حساب المياه", "رقم المشترك", "اشتراك رقم",
            "due date", "reminder", "rent", "cycle", "notes", "meter", "id number", "ejar", "contract",
            "electricity account", "water account", "subscriber"
        )

        var idx = 0
        for (line in rawLines) {
            val lower = line.lowercase()
            val waMatch = waLinkRegex.find(line)?.value.orEmpty()
            val phoneSearchLine = ejarRegex.replace(
                nonPhoneLabelAndNumberRegex.replace(urlRegex.replace(line, " "), " "),
                " "
            )
            val candidatePhoneRaw = phoneRegex.find(phoneSearchLine)?.value.orEmpty()
            val candidateDigits = candidatePhoneRaw.filter { it.isDigit() }
            val hasExplicitPhoneKeyword = Regex(
                """(?:جوال|هاتف|موبايل|تلفون|واتساب|اتصال|phone|mobile|tel|whatsapp)""",
                RegexOption.IGNORE_CASE
            ).containsMatchIn(lower)
            val hasRoleMarker = hasExplicitRoleKeyword(lower)
            val isLikelySaudiIdNotPhone = candidateDigits.length == 10 &&
                (candidateDigits.startsWith("1") || candidateDigits.startsWith("2")) &&
                !hasExplicitPhoneKeyword
            val isBareNonPhoneNumber = candidatePhoneRaw.isNotBlank() &&
                !hasExplicitPhoneKeyword &&
                waMatch.isBlank() &&
                (line.trim().all { it.isDigit() } ||
                    (!hasRoleMarker && !(candidatePhoneRaw.trim().startsWith("+") ||
                        candidatePhoneRaw.trim().startsWith("00") ||
                        candidateDigits.startsWith("05") ||
                        candidateDigits.startsWith("966"))))
            val rawPhone = if (isLikelySaudiIdNotPhone || isBareNonPhoneNumber) {
                ""
            } else {
                candidatePhoneRaw
            }.ifBlank { extractPhoneFromWhatsappUrl(waMatch) }

            val normalizedPhone = LeadAndTenantDedupHelper.normalizePhoneKey(rawPhone)
            val inferredRole = inferPersonRole(lower, results.isEmpty())

            val isMetadataLine = nonPersonLinePrefixes.any { lower.startsWith(it) || lower.startsWith("- $it") }
            if (isMetadataLine && !hasRoleMarker && normalizedPhone.isBlank() && waMatch.isBlank()) {
                continue
            }
            if (!hasRoleMarker && normalizedPhone.isBlank() && waMatch.isBlank()) {
                continue
            }

            val cleanName = cleanPersonName(nonPhoneLabelAndNumberRegex.replace(line, " "), rawPhone, waMatch)
            val usableCleanName = if (isNonPersonFragment(cleanName)) "" else cleanName
            if (usableCleanName.isBlank() && normalizedPhone.isBlank() && waMatch.isBlank()) continue

            val displayName = usableCleanName.ifBlank {
                if (normalizedPhone.isNotBlank()) normalizedPhone else "جهة تواصل ${idx + 1}"
            }

            val matchedTenant = findMatchingTenant(displayName, normalizedPhone, existingTenants)
            val finalRole = inferredRole ?: if (results.isEmpty()) UnitPersonRole.CONTACT_PERSON else UnitPersonRole.ADDITIONAL_PERSON

            val normDisplayPersonKey = normalizePersonMatchKey(displayName)
            val existingIdx = results.indexOfFirst { existing ->
                val samePhone = normalizedPhone.isNotBlank() && existing.primaryPhone == normalizedPhone
                val phonesCompatible = existing.primaryPhone.isBlank() ||
                    normalizedPhone.isBlank() ||
                    existing.primaryPhone == normalizedPhone
                val sameName = phonesCompatible &&
                    normDisplayPersonKey.isNotBlank() &&
                    normalizePersonMatchKey(existing.fullName) == normDisplayPersonKey
                samePhone || sameName
            }
            if (existingIdx >= 0) {
                val prev = results[existingIdx]
                val mergedNotes = listOf(prev.notes, line)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("\n")
                val upgradedFullName = if (
                    usableCleanName.isNotBlank() &&
                    (prev.fullName == prev.primaryPhone || prev.fullName.startsWith("جهة تواصل"))
                ) {
                    displayName
                } else {
                    prev.fullName
                }
                val upgradedRole = when {
                    !hasRoleMarker -> prev.role
                    prev.role == UnitPersonRole.CONTRACT_HOLDER -> prev.role
                    finalRole == UnitPersonRole.CONTRACT_HOLDER -> finalRole
                    prev.role == UnitPersonRole.TENANT && finalRole == UnitPersonRole.CONTACT_PERSON -> prev.role
                    else -> finalRole
                }
                results[existingIdx] = prev.copy(
                    fullName = upgradedFullName,
                    primaryPhone = prev.primaryPhone.ifBlank { normalizedPhone },
                    whatsappLink = prev.whatsappLink.ifBlank { waMatch },
                    role = upgradedRole,
                    notes = mergedNotes,
                    isPrimaryContact = prev.isPrimaryContact || finalRole == UnitPersonRole.CONTRACT_HOLDER
                )
            } else {
                idx++
                results.add(
                    DraftPersonItem(
                        tempId = "p_$idx",
                        fullName = displayName,
                        primaryPhone = normalizedPhone,
                        whatsappLink = waMatch,
                        role = finalRole,
                        isPrimaryContact = finalRole == UnitPersonRole.CONTRACT_HOLDER ||
                            (results.isEmpty() && finalRole != UnitPersonRole.OWNER),
                        notes = line,
                        matchedExistingTenantId = matchedTenant?.id,
                        matchedExistingTenantName = matchedTenant?.fullName,
                        conflictChoice = if (matchedTenant != null) {
                            ConflictResolutionChoice.MERGE_EXISTING
                        } else {
                            ConflictResolutionChoice.CREATE_NEW
                        }
                    )
                )
            }
        }

        if (results.isEmpty() && allowTitleDashFallback && title.contains("-")) {
            val tail = title.substringAfterLast("-").trim()
            val cleanedTail = cleanPersonName(tail, "", "")
            val normTail = LeadAndTenantDedupHelper.normalizeArabicComparable(cleanedTail)
            if (cleanedTail.length >= 2 &&
                !isNonPersonFragment(cleanedTail) &&
                !looksLikeActionTaskOrReminder(cleanedTail, "", false) &&
                !looksLikeMaintenanceOrExpense(cleanedTail, MsListClassification.GENERAL_TASKS, false, null) &&
                !normTail.contains("ايجار") &&
                !normTail.contains("ريال") &&
                !normTail.contains("صيانه") &&
                !normTail.contains("متابعه") &&
                !cleanedTail.all { it.isDigit() }
            ) {
                val matched = findMatchingTenant(cleanedTail, "", existingTenants)
                results.add(
                    DraftPersonItem(
                        tempId = "p_1",
                        fullName = cleanedTail,
                        role = UnitPersonRole.TENANT,
                        isPrimaryContact = true,
                        matchedExistingTenantId = matched?.id,
                        matchedExistingTenantName = matched?.fullName,
                        conflictChoice = if (matched != null) {
                            ConflictResolutionChoice.MERGE_EXISTING
                        } else {
                            ConflictResolutionChoice.CREATE_NEW
                        }
                    )
                )
            }
        }

        if (results.isNotEmpty() && results.none { it.isPrimaryContact }) {
            val holderIdx = results.indexOfFirst { it.role == UnitPersonRole.CONTRACT_HOLDER }
                .takeIf { it >= 0 } ?: 0
            results[holderIdx] = results[holderIdx].copy(isPrimaryContact = true)
        }
        return results
    }

    private fun hasExplicitNamedRoleLine(body: String): Boolean =
        body.lines().any { line ->
            val trimmed = line.trim()
            trimmed.contains(":") && hasExplicitRoleKeyword(trimmed.lowercase())
        }

    private fun hasExplicitRoleKeyword(lower: String): Boolean {
        val keywords = listOf(
            "حامل العقد", "صاحب العقد", "العقد باسم", "المستأجر", "مستأجر",
            "المالك", "مالك", "مدير السكن", "مشرف السكن", "مسؤول الدفع", "الدافع", "ساكن", "مقيم",
            "جهة تواصل", "تواصل", "مفوض", "شخص إضافي",
            "contract holder", "tenant", "owner", "landlord", "residence manager", "payment manager", "resident", "contact"
        )
        return keywords.any { lower.contains(it) }
    }

    private fun inferPersonRole(lower: String, isFirst: Boolean): UnitPersonRole? = when {
        lower.contains("حامل العقد") || lower.contains("صاحب العقد") ||
            lower.contains("العقد باسم") || lower.contains("contract holder") -> UnitPersonRole.CONTRACT_HOLDER
        lower.contains("المالك") || lower.contains("مالك") ||
            lower.contains("owner") || lower.contains("landlord") -> UnitPersonRole.OWNER
        lower.contains("مدير السكن") || lower.contains("مشرف السكن") ||
            lower.contains("residence manager") -> UnitPersonRole.RESIDENCE_MANAGER
        lower.contains("مسؤول الدفع") || lower.contains("الدافع") ||
            lower.contains("payment manager") || lower.contains("payer") -> UnitPersonRole.PAYMENT_MANAGER
        lower.contains("ساكن") || lower.contains("مقيم") || lower.contains("resident") -> UnitPersonRole.RESIDENT
        lower.contains("جهة تواصل") || lower.contains("للتواصل") ||
            lower.contains("تواصل") || lower.contains("contact") -> UnitPersonRole.CONTACT_PERSON
        lower.contains("مستأجر") || lower.contains("tenant") -> UnitPersonRole.TENANT
        lower.contains("إضافي") || lower.contains("additional") -> UnitPersonRole.ADDITIONAL_PERSON
        isFirst -> UnitPersonRole.CONTACT_PERSON
        else -> null
    }

    private fun normalizePersonMatchKey(name: String): String =
        LeadAndTenantDedupHelper.normalizeNameKey(name)
            .replace(Regex("""(?<=^|\s)عبد\s+"""), "عبد")

    private fun cleanPersonName(line: String, rawPhone: String, waLink: String): String {
        var text = line
        if (waLink.isNotBlank()) text = text.replace(waLink, " ")
        text = urlRegex.replace(text, " ")
        if (rawPhone.isNotBlank()) text = text.replace(rawPhone, " ")

        // إزالة المقاطع المالية أو التعاقدية الملحقة بالاسم بعد الفواصل (- أو |) دون التأثير على الأسماء المركبة
        val trailingMetadataAfterDashRegex = Regex(
            """\s*[-–—|]\s*(?:إيجار|ايجار|الإيجار|الايجار|دفع(?:ة|ه)?|تأمين|التأمين|تامين|سعي|وساطة|عمولة|مديونية|متأخرات|ذمة|رسوم|غرامة|عقد|إخلاء|اخلاء|مغادر|غادر|ربع\s*سنوي|نصف\s*سنوي|شهري|سنوي|يومي|ريال|ر\.س|درهم|دولار|شقة|وحدة|فيلا|محل|مكتب|غرفة|غير\s*مسدد|مسدد|متأخر|rent|lease|ejar|deposit|brokerage|commission|fee|arrears|debt|sar|aed|usd|monthly|quarterly|yearly|unit|apt|suite|paid|unpaid|overdue|\d+(?:[.,]\d+)?\s*(?:ريال|ر\.س|درهم|دولار|sar|aed|usd|%)?\s*$).*$""",
            RegexOption.IGNORE_CASE
        )
        text = trailingMetadataAfterDashRegex.replace(text, " ")

        val labelsToStrip = listOf(
            "المستأجر السابق", "مستأجر سابق", "المستأجر الحالي", "مستأجر حالي",
            "حامل العقد", "صاحب العقد", "العقد باسم", "المستأجر", "مستأجر",
            "المالك", "مالك", "مدير السكن", "مشرف السكن", "مسؤول الدفع", "الدافع", "ساكن", "مقيم",
            "جهة تواصل", "للتواصل", "تواصل", "واتساب", "جوال", "هاتف", "رقم",
            "شخص إضافي", "باسم", "السابق", "الحالي", "سابقاً", "سابقا",
            "former tenant", "previous tenant", "current tenant", "active tenant",
            "contract holder", "tenant", "owner", "landlord", "residence manager",
            "payment manager", "resident", "contact person", "contact", "whatsapp", "phone"
        )
        for (lbl in labelsToStrip.sortedByDescending { it.length }) {
            text = text.replace(Regex("""(?i)\b${Regex.escape(lbl)}\b|${Regex.escape(lbl)}"""), " ")
        }
        return text
            .replace(Regex("""\(\s*\)|\[\s*]"""), " ")
            .replace(Regex("""^[\s\-•*:()\[\]،,]+|[\s\-•*:()\[\]،,]+$"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    private fun isNonPersonFragment(candidate: String): Boolean {
        val norm = LeadAndTenantDedupHelper.normalizeArabicComparable(candidate)
        if (norm.isBlank()) return true
        val junkTokens = listOf(
            "ملاحظه", "رقم هويه", "عداد", "عرض سعر", "اتصال ب", "تواصل مع",
            "حول الموعد", "للموقع", "للاحتفاظ", "الاستحقاق", "تاريخ الاستحقاق",
            "مراجعه", "مراجعه السعر", "بدون مبلغ", "السعر", "لاحقا",
            "note", "call", "follow up", "meter", "estimate", "review", "price", "pending"
        )
        return junkTokens.any { norm == it || norm.startsWith("$it ") }
    }

    private fun extractPhoneFromWhatsappUrl(url: String): String {
        if (url.isBlank()) return ""
        val waMe = Regex("""wa\.me/(\d{7,15})""", RegexOption.IGNORE_CASE).find(url)
        if (waMe != null) return waMe.groupValues[1]
        val apiWa = Regex("""phone=(\d{7,15})""", RegexOption.IGNORE_CASE).find(url)
        if (apiWa != null) return apiWa.groupValues[1]
        return ""
    }

    private fun extractAttachments(task: MsTodoTask): List<DraftAttachmentItem> {
        return task.attachments.map { att ->
            val lower = att.name.lowercase()
            val cat = when {
                lower.contains("هوية") || lower.contains("اقامة") || lower.contains("إقامة") ||
                    lower.contains("id") || lower.contains("iqama") || lower.contains("passport") ->
                    DraftAttachmentCategory.ID_DOCUMENT
                lower.contains("عقد") || lower.contains("ايجار") || lower.contains("إيجار") ||
                    lower.contains("contract") || lower.contains("lease") ->
                    DraftAttachmentCategory.CONTRACT
                else -> DraftAttachmentCategory.GENERAL
            }
            val inspection = AttachmentTextExtractor.inspectInlineBase64Attachment(att, task.listId, task.id)
            DraftAttachmentItem(
                sourceListId = task.listId,
                sourceTaskId = task.id,
                sourceAttachmentId = att.id,
                fileName = att.name.ifBlank { "attachment_${att.id}" },
                contentType = att.contentType.ifBlank { "application/octet-stream" },
                sizeBytes = att.size,
                category = cat,
                isReferenceAttachment = att.isReferenceAttachment,
                externalUrl = att.sourceUrl,
                contentBytesBase64 = att.contentBytesBase64,
                actualMimeType = inspection?.actualMimeType.orEmpty(),
                detectedFormat = inspection?.actualFormat,
                extensionMismatch = inspection?.extensionMismatch ?: false,
                extractionStatus = inspection?.status ?: AttachmentExtractionStatus.NOT_RUN,
                extractedText = inspection?.extractedText.orEmpty(),
                extractionFailureReason = inspection?.failureReasonAr.orEmpty(),
                needsOcr = inspection?.needsOcr ?: false,
                sha256 = inspection?.sha256.orEmpty()
            )
        }
    }

    private fun extractNonWhatsappDocumentLinks(
        body: String,
        linkedResources: List<MsLinkedResource>
    ): List<String> {
        val urls = linkedSetOf<String>()
        urlRegex.findAll(body).forEach { match ->
            val url = match.value
            if (!waLinkRegex.matches(url)) urls.add(url)
        }
        linkedResources.forEach { res ->
            if (res.webUrl.isNotBlank() && !waLinkRegex.matches(res.webUrl)) {
                urls.add(res.webUrl)
            }
        }
        return urls.toList()
    }

    private fun findMatchingUnit(parsedUnit: String, existingUnits: List<UnitEntity>): UnitEntity? {
        val normTarget = normalizeUnitComparable(parsedUnit)
        val digitsTarget = Formatters.toLatinDigits(parsedUnit).filter { it.isDigit() }
        return existingUnits.find { existing ->
            val normExisting = normalizeUnitComparable(existing.unitNumber)
            val digitsExisting = Formatters.toLatinDigits(existing.unitNumber).filter { it.isDigit() }
            normExisting == normTarget ||
                (digitsTarget.isNotBlank() && digitsTarget == digitsExisting)
        }
    }

    internal fun normalizeUnitComparable(raw: String): String {
        return LeadAndTenantDedupHelper.normalizeArabicComparable(raw)
            .replace("رقم", "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun findMatchingTenant(
        name: String,
        normalizedPhone: String,
        existingTenants: List<TenantEntity>
    ): TenantEntity? {
        if (normalizedPhone.isNotBlank()) {
            val dup = LeadAndTenantDedupHelper.findDuplicateTenant(
                primaryPhone = normalizedPhone,
                existingTenants = existingTenants
            )
            if (dup != null) return dup.first
        }
        val normName = LeadAndTenantDedupHelper.normalizeNameKey(name)
        if (normName.isBlank()) return null
        return existingTenants.find {
            LeadAndTenantDedupHelper.normalizeNameKey(it.fullName) == normName
        }
    }

    internal fun computeTaskContentHash(task: MsTodoTask): String {
        val canonical = buildString {
            append(task.id).append('|')
            append(task.listId).append('|')
            append(task.title.trim()).append('|')
            append(task.bodyContent.trim()).append('|')
            append(task.status).append('|')
            append(task.importance).append('|')
            append(task.dueDateIso).append('|')
            append(task.completedDateTimeIso).append('|')
            append(task.reminderDateTimeIso).append('|')
            append(task.recurrencePatternType).append('|')
            append(task.recurrenceInterval).append('|')
            append(task.recurrenceDayOfMonth ?: "").append('|')
            append(task.recurrenceMonth ?: "").append('|')
            append(task.recurrenceRangeType).append('|')
            append(task.recurrenceStartDate).append('|')
            append(task.recurrenceEndDate).append('|')
            append(task.recurrenceNumberOfOccurrences ?: "").append('|')
            append(task.categories.sorted().joinToString(",")).append('|')
            task.attachments.sortedBy { it.id }.forEach { a ->
                append(a.id).append(':').append(a.name).append(':').append(a.size).append(';')
            }
            task.linkedResources.sortedBy { it.id }.forEach { r ->
                append(r.id).append(':').append(r.webUrl).append(';')
            }
        }
        return sha256Hex(canonical)
    }

    internal fun computeListContentHash(list: MsTodoList, classification: MsListClassification): String {
        val canonical = "${list.id}|${list.displayName.trim()}|${list.wellknownListName}|${classification.name}"
        return sha256Hex(canonical)
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun buildCalendarMillis(
        year: Int = Calendar.getInstance().get(Calendar.YEAR),
        month1Based: Int,
        day: Int
    ): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (month1Based - 1).coerceIn(0, 11))
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, day.coerceIn(1, maxDay))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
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

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
