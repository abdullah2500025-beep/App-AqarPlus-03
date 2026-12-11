package com.example.notifications

import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.LegalActionEntity
import com.example.data.local.NotificationCategory
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.BalanceResolutionResult
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.RiyadhDate
import com.example.localization.localizedLabel
import com.example.ui.components.NavRoutes
import com.example.utils.Formatters
import kotlin.math.abs

data class ScheduledNotificationItem(
    val dedupKey: String,
    val notificationId: Int,
    val category: NotificationCategory,
    val title: String,
    val body: String,
    val triggerAtMillis: Long,
    val targetRoute: String,
    val targetEntityId: Long? = null,
    val tenantId: Long? = null,
    val installmentId: Long? = null,
    val paymentId: Long? = null
)

data class NotificationDeepLinkRequest(
    val navRoute: String? = null,
    val dedupKey: String? = null,
    val category: String? = null,
    val targetEntityId: Long? = null,
    val tenantId: Long? = null,
    val installmentId: Long? = null,
    val paymentId: Long? = null
)

data class NotificationDeepLinkResult(
    val route: String,
    val redirectedFromDeletedEntity: Boolean = false
)

object NotificationDeepLinkResolver {

    fun resolve(
        request: NotificationDeepLinkRequest,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        scheduledInstallments: List<ScheduledInstallmentEntity>,
        units: List<UnitEntity>
    ): NotificationDeepLinkResult {
        val rawRoute = request.navRoute?.trim()?.takeIf { it.isNotEmpty() }
        val categoryEnum = request.category?.let { raw ->
            NotificationCategory.entries.find { it.name == raw }
        }
        val routeTenantId = rawRoute
            ?.takeIf { it.startsWith("tenant_detail/") }
            ?.removePrefix("tenant_detail/")
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
        val routeUnitId = rawRoute
            ?.takeIf { it.startsWith("unit_detail/") }
            ?.removePrefix("unit_detail/")
            ?.toLongOrNull()
            ?.takeIf { it > 0L }

        val tenantIds = tenants.asSequence().map { it.id }.toHashSet()
        val unitIds = units.asSequence().map { it.id }.toHashSet()

        if (routeUnitId != null && categoryEnum != NotificationCategory.RENT_PAYMENT && request.tenantId == null && request.paymentId == null) {
            return if (routeUnitId in unitIds) {
                NotificationDeepLinkResult(NavRoutes.unitDetail(routeUnitId))
            } else {
                NotificationDeepLinkResult(NavRoutes.PROPERTIES, redirectedFromDeletedEntity = true)
            }
        }

        val hasAnyEntityId = request.tenantId != null ||
            request.paymentId != null ||
            request.installmentId != null ||
            request.targetEntityId != null ||
            routeTenantId != null

        // Preserve explicit non-tenant destinations such as test notifications (DASHBOARD with no IDs),
        // CONTRACTS_ARCHIVE (unless explicitly targeting a tenant_detail route), CALENDAR_TASKS,
        // and maintenance expense items on FINANCIALS.
        if (categoryEnum == NotificationCategory.CONTRACT_EXPIRY && routeTenantId == null) {
            return NotificationDeepLinkResult(rawRoute ?: NavRoutes.CONTRACTS_ARCHIVE)
        }
        if (categoryEnum == NotificationCategory.TASK_REMINDER && routeTenantId == null) {
            return NotificationDeepLinkResult(rawRoute ?: NavRoutes.CALENDAR_TASKS)
        }
        if (categoryEnum == NotificationCategory.MAINTENANCE && routeTenantId == null && request.paymentId == null && request.installmentId == null && request.tenantId == null) {
            return NotificationDeepLinkResult(rawRoute ?: NavRoutes.FINANCIALS)
        }
        if (!hasAnyEntityId && rawRoute != null) {
            return NotificationDeepLinkResult(rawRoute)
        }

        val isPaymentOrTenantIntent = routeTenantId != null ||
            categoryEnum == NotificationCategory.RENT_PAYMENT ||
            request.paymentId != null ||
            request.installmentId != null ||
            request.tenantId != null

        if (isPaymentOrTenantIntent) {
            val lookupPaymentId = request.paymentId?.takeIf { it > 0L }
                ?: request.targetEntityId?.takeIf { it > 0L && (categoryEnum == NotificationCategory.RENT_PAYMENT || rawRoute == NavRoutes.FINANCIALS) }
            val matchedPayment = lookupPaymentId?.let { pid -> payments.find { it.id == pid } }

            val lookupInstallmentId = request.installmentId?.takeIf { it > 0L }
                ?: matchedPayment?.installmentId?.takeIf { it > 0L }
            val matchedInstallment = lookupInstallmentId?.let { iid -> scheduledInstallments.find { it.id == iid } }

            val candidateTenantId = matchedPayment?.tenantId?.takeIf { it > 0L }
                ?: matchedInstallment?.tenantId?.takeIf { it > 0L }
                ?: request.tenantId?.takeIf { it > 0L }
                ?: routeTenantId

            if (candidateTenantId != null) {
                return if (candidateTenantId in tenantIds) {
                    NotificationDeepLinkResult(NavRoutes.tenantDetail(candidateTenantId))
                } else {
                    val historicalDestination = if (categoryEnum == NotificationCategory.CONTRACT_EXPIRY) {
                        NavRoutes.CONTRACTS_ARCHIVE
                    } else {
                        NavRoutes.FINANCIALS
                    }
                    NotificationDeepLinkResult(historicalDestination, redirectedFromDeletedEntity = true)
                }
            }

            if (request.paymentId != null || request.installmentId != null || (categoryEnum == NotificationCategory.RENT_PAYMENT && request.targetEntityId != null)) {
                return NotificationDeepLinkResult(NavRoutes.FINANCIALS, redirectedFromDeletedEntity = true)
            }
        }

        return NotificationDeepLinkResult(rawRoute ?: NavRoutes.DASHBOARD)
    }
}

data class NotificationPlan(
    val dueItems: List<ScheduledNotificationItem>,
    val futureItems: List<ScheduledNotificationItem>
) {
    val allItems: List<ScheduledNotificationItem>
        get() = dueItems + futureItems

    val nextTriggerMillis: Long?
        get() = futureItems.minOfOrNull { it.triggerAtMillis }
}

object NotificationPlanner {

    fun stableNotificationId(dedupKey: String): Int {
        var hash = 0x811C9DC5.toInt()
        for (ch in dedupKey) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        val positive = abs(hash)
        return (positive % 1_900_000_000) + 1000
    }

    fun dayEpoch(millis: Long): Long {
        return RiyadhDate.fromEpochMillis(millis).toEpochDay()
    }

    fun startOfDay(millis: Long): Long {
        return RiyadhDate.startOfDayMillis(millis)
    }

    fun atHourOfDay(millis: Long, hourOfDay: Int): Long {
        return RiyadhDate.atHourOfDayMillis(millis, hourOfDay)
    }

    fun resolveTaskTriggerMillis(dueDateMillis: Long, defaultHour: Int): Long {
        return if (RiyadhDate.isMidnightLocalTime(dueDateMillis)) {
            atHourOfDay(dueDateMillis, defaultHour)
        } else {
            dueDateMillis
        }
    }

    fun computePlan(
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>,
        tasks: List<TaskEventEntity>,
        settings: CompanySettings,
        nowMillis: Long,
        scheduledInstallments: List<ScheduledInstallmentEntity> = emptyList(),
        collectionTransactions: List<PaymentCollectionTransactionEntity> = emptyList(),
        legalActions: List<LegalActionEntity> = emptyList(),
        balanceResolution: BalanceResolutionResult? = null
    ): NotificationPlan {
        if (!settings.notificationsEnabled) {
            return NotificationPlan(emptyList(), emptyList())
        }

        val items = mutableListOf<ScheduledNotificationItem>()
        val todayDate = RiyadhDate.fromEpochMillis(nowMillis)
        val todayStart = todayDate.toStartOfDayMillis()
        val todayDay = todayDate.toEpochDay()
        val reminderHour = settings.reminderHourOfDay.coerceIn(0, 23)
        val currency = settings.currencySymbol
        val lang = settings.languageCode
        val isEn = lang == "en"
        val propertyById = properties.associateBy { it.id }
        val tenantById = tenants.associateBy { it.id }
        val existingTenantIds = tenantById.keys

        // 1. Rent & Payment Dues (Upcoming, Due Today, Overdue)
        if (settings.notifyRentDue) {
            val leadDays = settings.rentReminderDaysBefore.coerceIn(0, 14)
            val resolvedBalances = balanceResolution ?: PaymentClaimBalanceResolver.resolve(
                installments = scheduledInstallments,
                payments = payments,
                transactions = collectionTransactions,
                legalActions = legalActions
            )
            payments.asSequence()
                .filter { resolvedBalances.isCollectibleOpenClaim(it) }
                .forEach { payment ->
                    val effectiveAmount = resolvedBalances.resolvedDisplayAmount(payment)
                    if (effectiveAmount <= 0.004) {
                        return@forEach
                    }
                    val dueDate = RiyadhDate.fromEpochMillis(payment.dueDateMillis)
                    val linkedTenant = payment.tenantId?.let { tenantById[it] }
                    if (linkedTenant != null &&
                        !linkedTenant.isActive &&
                        payment.categoryEnum == PaymentCategory.RENT
                    ) {
                        val evictionBoundary = RiyadhDate.fromEpochMillis(
                            linkedTenant.evictedAtMillis ?: linkedTenant.leaseEndMillis
                        )
                        val isFutureOrPostEviction =
                            (payment.statusEnum != PaymentStatus.OVERDUE && dueDate >= todayDate) ||
                                dueDate > evictionBoundary
                        if (isFutureOrPostEviction) {
                            return@forEach
                        }
                    }
                    val dueDayStart = dueDate.toStartOfDayMillis()
                    val dueDayEpoch = dueDate.toEpochDay()
                    val unitTag = payment.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                        if (isEn) " • Unit $it" else " • وحدة $it"
                    } ?: ""
                    val propTag = payment.propertyNameSnapshot.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    val formattedAmount = Formatters.formatAmount(effectiveAmount, currency)
                    val formattedDueDate = Formatters.formatDate(payment.dueDateMillis)
                    val categoryLabel = payment.categoryEnum.localizedLabel(lang)
                    val paymentTenantId = payment.tenantId?.takeIf { it > 0L }
                    val paymentInstallmentId = payment.installmentId?.takeIf { it > 0L }
                    val paymentTargetRoute = if (paymentTenantId != null && paymentTenantId in existingTenantIds) {
                        NavRoutes.tenantDetail(paymentTenantId)
                    } else {
                        NavRoutes.FINANCIALS
                    }

                    // Overdue check (status marked OVERDUE OR calendar day is strictly before today)
                    if (payment.statusEnum == PaymentStatus.OVERDUE || dueDate < todayDate) {
                        val daysOverdue = dueDate.daysUntil(todayDate).coerceAtLeast(1)
                        val overdueBucket = (daysOverdue - 1) / 3
                        val key = "pay_overdue_${payment.id}_b$overdueBucket"
                        val nextBucketDayStart = dueDate.plusDays((overdueBucket + 1) * 3 + 1).toStartOfDayMillis()
                        val trigger = minOf(nowMillis, atHourOfDay(todayStart, reminderHour))
                        items.add(
                            ScheduledNotificationItem(
                                dedupKey = key,
                                notificationId = stableNotificationId(key),
                                category = NotificationCategory.RENT_PAYMENT,
                                title = if (isEn) "Overdue Payment: ${payment.tenantNameSnapshot}" else "دفعة متأخرة: ${payment.tenantNameSnapshot}",
                                body = if (isEn) {
                                    "$categoryLabel of $formattedAmount$unitTag$propTag due • Due $formattedDueDate ($daysOverdue day(s) overdue)"
                                } else {
                                    "مستحق $categoryLabel بمبلغ $formattedAmount$unitTag$propTag • تاريخ الاستحقاق $formattedDueDate (متأخر $daysOverdue يوم)"
                                },
                                triggerAtMillis = trigger,
                                targetRoute = paymentTargetRoute,
                                targetEntityId = payment.id,
                                tenantId = paymentTenantId,
                                installmentId = paymentInstallmentId,
                                paymentId = payment.id
                            )
                        )
                        // Next reminder cycle for ongoing overdue debt
                        val nextKey = "pay_overdue_${payment.id}_b${overdueBucket + 1}"
                        items.add(
                            ScheduledNotificationItem(
                                dedupKey = nextKey,
                                notificationId = stableNotificationId(nextKey),
                                category = NotificationCategory.RENT_PAYMENT,
                                title = if (isEn) "Overdue Payment Reminder: ${payment.tenantNameSnapshot}" else "تذكير دفعة متأخرة: ${payment.tenantNameSnapshot}",
                                body = if (isEn) {
                                    "$categoryLabel of $formattedAmount$unitTag remains unpaid since $formattedDueDate"
                                } else {
                                    "ما زالت دفعة $categoryLabel بقيمة $formattedAmount$unitTag غير مسددة منذ $formattedDueDate"
                                },
                                triggerAtMillis = atHourOfDay(nextBucketDayStart, reminderHour),
                                targetRoute = paymentTargetRoute,
                                targetEntityId = payment.id,
                                tenantId = paymentTenantId,
                                installmentId = paymentInstallmentId,
                                paymentId = payment.id
                            )
                        )
                    } else {
                        // Upcoming advance reminder
                        if (leadDays > 0) {
                            val upcomingDate = dueDate.minusDays(leadDays)
                            if (upcomingDate >= todayDate) {
                                val upcomingDayStart = upcomingDate.toStartOfDayMillis()
                                val upKey = "pay_upcoming_${payment.id}_${dueDayEpoch}_$leadDays"
                                items.add(
                                    ScheduledNotificationItem(
                                        dedupKey = upKey,
                                        notificationId = stableNotificationId(upKey),
                                        category = NotificationCategory.RENT_PAYMENT,
                                        title = if (isEn) "Upcoming Due: $categoryLabel" else "اقترب موعد استحقاق $categoryLabel",
                                        body = if (isEn) {
                                            "${payment.tenantNameSnapshot}$unitTag$propTag • Amount $formattedAmount due on $formattedDueDate"
                                        } else {
                                            "${payment.tenantNameSnapshot}$unitTag$propTag • مبلغ $formattedAmount يستحق في $formattedDueDate"
                                        },
                                        triggerAtMillis = atHourOfDay(upcomingDayStart, reminderHour),
                                        targetRoute = paymentTargetRoute,
                                        targetEntityId = payment.id,
                                        tenantId = paymentTenantId,
                                        installmentId = paymentInstallmentId,
                                        paymentId = payment.id
                                    )
                                )
                            }
                        }

                        // Exact due-day reminder
                        val dueKey = "pay_due_${payment.id}_$dueDayEpoch"
                        items.add(
                            ScheduledNotificationItem(
                                dedupKey = dueKey,
                                notificationId = stableNotificationId(dueKey),
                                category = NotificationCategory.RENT_PAYMENT,
                                title = if (isEn) "Due Today ($categoryLabel): ${payment.tenantNameSnapshot}" else "اليوم موعد سداد $categoryLabel: ${payment.tenantNameSnapshot}",
                                body = if (isEn) {
                                    "Amount due today: $formattedAmount$unitTag$propTag • Receipt ${payment.receiptNumber}"
                                } else {
                                    "المبلغ المستحق اليوم $formattedAmount$unitTag$propTag • سند ${payment.receiptNumber}"
                                },
                                triggerAtMillis = atHourOfDay(dueDayStart, reminderHour),
                                targetRoute = paymentTargetRoute,
                                targetEntityId = payment.id,
                                tenantId = paymentTenantId,
                                installmentId = paymentInstallmentId,
                                paymentId = payment.id
                            )
                        )
                    }
                }
        }

        // 2. Contract Expiry & Renewal Reminders
        if (settings.notifyContractExpiry) {
            val maxLeadDays = settings.contractReminderDaysBefore.coerceIn(1, 90)
            val candidateMilestones = listOf(maxLeadDays, 15, 7, 3, 1, 0)
                .filter { it <= maxLeadDays }
                .distinct()
                .sortedDescending()

            tenants.asSequence()
                .filter { it.isActive }
                .forEach { tenant ->
                    val leaseEndDate = RiyadhDate.fromEpochMillis(tenant.leaseEndMillis)
                    val leaseEndDayEpoch = leaseEndDate.toEpochDay()
                    val formattedEndDate = Formatters.formatDate(tenant.leaseEndMillis)
                    val linkedUnits = tenant.allUnitIds.mapNotNull { uid -> units.find { it.id == uid } }
                    val propInfo = (tenant.propertyId ?: linkedUnits.firstOrNull()?.propertyId)?.let { pid -> propertyById[pid] }
                    val locationSuffix = buildString {
                        if (linkedUnits.isNotEmpty()) {
                            val joined = linkedUnits.joinToString(if (isEn) ", " else "، ") { it.unitNumber }
                            append(if (isEn) " • Unit $joined" else " • وحدة $joined")
                        }
                        if (propInfo != null) append(" (${propInfo.name})")
                    }

                    if (leaseEndDate < todayDate) {
                        val daysExpired = leaseEndDate.daysUntil(todayDate).coerceAtLeast(1)
                        val weekBucket = (daysExpired - 1) / 7
                        val key = "contract_expired_${tenant.id}_w$weekBucket"
                        items.add(
                            ScheduledNotificationItem(
                                dedupKey = key,
                                notificationId = stableNotificationId(key),
                                category = NotificationCategory.CONTRACT_EXPIRY,
                                title = if (isEn) "Expired Lease: ${tenant.fullName}" else "عقد إيجار منتهٍ: ${tenant.fullName}",
                                body = if (isEn) {
                                    "Lease ended on $formattedEndDate ($daysExpired day(s) ago)$locationSuffix • Please renew or archive"
                                } else {
                                    "انتهى العقد بتاريخ $formattedEndDate (منذ $daysExpired يوم)$locationSuffix • يرجى التجديد أو الأرشفة"
                                },
                                triggerAtMillis = minOf(nowMillis, atHourOfDay(todayStart, reminderHour)),
                                targetRoute = NavRoutes.CONTRACTS_ARCHIVE,
                                targetEntityId = tenant.id,
                                tenantId = tenant.id
                            )
                        )
                    } else {
                        val daysRemaining = todayDate.daysUntil(leaseEndDate)
                        // Pick milestones that are >= today OR already missed within active lead window
                        val nextOrCurrentMilestones = candidateMilestones.filter { milestone ->
                            val triggerDate = leaseEndDate.minusDays(milestone)
                            triggerDate >= todayDate || daysRemaining <= milestone
                        }
                        // Post the tightest already-due milestone immediately once, and schedule future milestones
                        val alreadyDueMilestone = nextOrCurrentMilestones
                            .filter { leaseEndDate.minusDays(it) <= todayDate }
                            .minOrNull()

                        if (alreadyDueMilestone != null) {
                            val key = "contract_${tenant.id}_${alreadyDueMilestone}d_$leaseEndDayEpoch"
                            val triggerDate = leaseEndDate.minusDays(alreadyDueMilestone)
                            val triggerMillis = if (triggerDate < todayDate) {
                                minOf(nowMillis, atHourOfDay(todayStart, reminderHour))
                            } else {
                                atHourOfDay(todayStart, reminderHour)
                            }
                            val title = if (daysRemaining <= 0) {
                                if (isEn) "Lease Ends Today: ${tenant.fullName}" else "ينتهي عقد الإيجار اليوم: ${tenant.fullName}"
                            } else {
                                if (isEn) "Lease Expiry Alert: ${tenant.fullName}" else "تنبيه انتهاء عقد: ${tenant.fullName}"
                            }
                            val body = if (daysRemaining <= 0) {
                                if (isEn) "Tenant lease ends today ($formattedEndDate)$locationSuffix" else "ينتهي عقد المستأجر اليوم ($formattedEndDate)$locationSuffix"
                            } else {
                                if (isEn) "$daysRemaining day(s) remaining until lease expiry ($formattedEndDate)$locationSuffix" else "متبقي $daysRemaining يوم على انتهاء العقد ($formattedEndDate)$locationSuffix"
                            }
                            items.add(
                                ScheduledNotificationItem(
                                    dedupKey = key,
                                    notificationId = stableNotificationId(key),
                                    category = NotificationCategory.CONTRACT_EXPIRY,
                                    title = title,
                                    body = body,
                                    triggerAtMillis = triggerMillis,
                                    targetRoute = NavRoutes.CONTRACTS_ARCHIVE,
                                    targetEntityId = tenant.id,
                                    tenantId = tenant.id
                                )
                            )
                        }

                        // Future upcoming milestones
                        nextOrCurrentMilestones
                            .filter { leaseEndDate.minusDays(it) > todayDate }
                            .forEach { milestone ->
                                val triggerDayStart = leaseEndDate.minusDays(milestone).toStartOfDayMillis()
                                val key = "contract_${tenant.id}_${milestone}d_$leaseEndDayEpoch"
                                items.add(
                                    ScheduledNotificationItem(
                                        dedupKey = key,
                                        notificationId = stableNotificationId(key),
                                        category = NotificationCategory.CONTRACT_EXPIRY,
                                        title = if (milestone == 0) {
                                            if (isEn) "Lease Ends Today: ${tenant.fullName}" else "ينتهي عقد الإيجار اليوم: ${tenant.fullName}"
                                        } else {
                                            if (isEn) "Lease Expiring Soon: ${tenant.fullName}" else "اقترب انتهاء عقد: ${tenant.fullName}"
                                        },
                                        body = if (milestone == 0) {
                                            if (isEn) "Tenant lease ends today ($formattedEndDate)$locationSuffix" else "ينتهي عقد المستأجر اليوم ($formattedEndDate)$locationSuffix"
                                        } else {
                                            if (isEn) "$milestone day(s) remaining until lease expiry ($formattedEndDate)$locationSuffix" else "متبقي $milestone يوم على انتهاء العقد ($formattedEndDate)$locationSuffix"
                                        },
                                        triggerAtMillis = atHourOfDay(triggerDayStart, reminderHour),
                                        targetRoute = NavRoutes.CONTRACTS_ARCHIVE,
                                        targetEntityId = tenant.id,
                                        tenantId = tenant.id
                                    )
                                )
                            }
                    }
                }
        }

        // 3. Tasks & Appointments Reminders
        if (settings.notifyTasks) {
            tasks.asSequence()
                .filter { !it.isCompleted }
                .forEach { task ->
                    val dueDate = RiyadhDate.fromEpochMillis(task.dueDateMillis)
                    val dueDayEpoch = dueDate.toEpochDay()
                    val notesLine = task.notes.trim().takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                    val taskCatLabel = task.categoryEnum.localizedLabel(lang)
                    if (dueDate < todayDate) {
                        val daysOverdue = dueDate.daysUntil(todayDate).coerceAtLeast(1)
                        val bucket = (daysOverdue - 1) / 3
                        val key = "task_overdue_${task.id}_b$bucket"
                        items.add(
                            ScheduledNotificationItem(
                                dedupKey = key,
                                notificationId = stableNotificationId(key),
                                category = NotificationCategory.TASK_REMINDER,
                                title = if (isEn) "Overdue Task: ${task.title}" else "مهمة متأخرة: ${task.title}",
                                body = if (isEn) {
                                    "$taskCatLabel since ${Formatters.formatDate(task.dueDateMillis)}$notesLine"
                                } else {
                                    "$taskCatLabel منذ ${Formatters.formatDate(task.dueDateMillis)}$notesLine"
                                },
                                triggerAtMillis = minOf(nowMillis, atHourOfDay(todayStart, reminderHour)),
                                targetRoute = NavRoutes.CALENDAR_TASKS,
                                targetEntityId = task.id
                            )
                        )
                    } else {
                        val triggerMillis = resolveTaskTriggerMillis(task.dueDateMillis, reminderHour)
                        val key = "task_due_${task.id}_$dueDayEpoch"
                        items.add(
                            ScheduledNotificationItem(
                                dedupKey = key,
                                notificationId = stableNotificationId(key),
                                category = NotificationCategory.TASK_REMINDER,
                                title = if (isEn) "$taskCatLabel Reminder: ${task.title}" else "تذكير $taskCatLabel: ${task.title}",
                                body = if (isEn) {
                                    "Scheduled ${Formatters.formatDate(task.dueDateMillis)}$notesLine"
                                } else {
                                    "الموعد ${Formatters.formatDate(task.dueDateMillis)}$notesLine"
                                },
                                triggerAtMillis = triggerMillis,
                                targetRoute = NavRoutes.CALENDAR_TASKS,
                                targetEntityId = task.id
                            )
                        )
                    }
                }
        }

        // 4. Maintenance & Pending Expense Reminders
        if (settings.notifyMaintenance) {
            expenses.asSequence()
                .filter { it.statusEnum == ExpenseStatus.PENDING }
                .forEach { expense ->
                    val expenseDate = RiyadhDate.fromEpochMillis(expense.dateMillis)
                    val expenseDayEpoch = expenseDate.toEpochDay()
                    val unitInfo = expense.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                        if (isEn) " • Unit $it" else " • وحدة $it"
                    } ?: ""
                    val propInfo = expense.propertyNameSnapshot.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    val isMaint = expense.categoryEnum == ExpenseCategory.MAINTENANCE
                    val prefixTitle = if (isEn) {
                        if (isMaint) "Maintenance Due" else "Expense Due"
                    } else {
                        if (isMaint) "صيانة مستحقة" else "مصروف مستحق"
                    }
                    val key = "expense_${expense.id}_$expenseDayEpoch"
                    val triggerMillis = if (expenseDate <= todayDate) {
                        minOf(nowMillis, atHourOfDay(todayStart, reminderHour))
                    } else {
                        atHourOfDay(expenseDate.toStartOfDayMillis(), reminderHour)
                    }
                    items.add(
                        ScheduledNotificationItem(
                            dedupKey = key,
                            notificationId = stableNotificationId(key),
                            category = NotificationCategory.MAINTENANCE,
                            title = "$prefixTitle: ${expense.title}",
                            body = if (isEn) {
                                "Amount ${Formatters.formatAmount(expense.amount, currency)}$unitInfo$propInfo • Date ${Formatters.formatDate(expense.dateMillis)}"
                            } else {
                                "المبلغ ${Formatters.formatAmount(expense.amount, currency)}$unitInfo$propInfo • تاريخ ${Formatters.formatDate(expense.dateMillis)}"
                            },
                            triggerAtMillis = triggerMillis,
                            targetRoute = NavRoutes.FINANCIALS,
                            targetEntityId = expense.id
                        )
                    )
                }

            val weekBucket = todayDay / 7
            units.asSequence()
                .filter { it.statusEnum == UnitStatus.MAINTENANCE }
                .forEach { unit ->
                    val propName = propertyById[unit.propertyId]?.name.orEmpty()
                    val propSuffix = propName.takeIf { it.isNotBlank() }?.let {
                        if (isEn) " in $it" else " في $it"
                    } ?: ""
                    val key = "unit_maint_${unit.id}_w$weekBucket"
                    items.add(
                        ScheduledNotificationItem(
                            dedupKey = key,
                            notificationId = stableNotificationId(key),
                            category = NotificationCategory.MAINTENANCE,
                            title = if (isEn) "Unit Under Maintenance: ${unit.unitNumber}" else "وحدة قيد الصيانة: ${unit.unitNumber}",
                            body = if (isEn) {
                                "Unit ${unit.unitNumber}$propSuffix is still under maintenance • Follow up or set vacant when ready"
                            } else {
                                "الوحدة ${unit.unitNumber}$propSuffix ما زالت في حالة الصيانة • يرجى المتابعة أو إعادتها للشاغر عند الجاهزية"
                            },
                            triggerAtMillis = atHourOfDay(todayStart, reminderHour),
                            targetRoute = NavRoutes.unitDetail(unit.id),
                            targetEntityId = unit.id
                        )
                    )
                }
        }

        val deduplicated = items.distinctBy { it.dedupKey }
        val (due, future) = deduplicated.partition { it.triggerAtMillis <= nowMillis }
        return NotificationPlan(
            dueItems = due.sortedBy { it.triggerAtMillis },
            futureItems = future.sortedBy { it.triggerAtMillis }
        )
    }
}
