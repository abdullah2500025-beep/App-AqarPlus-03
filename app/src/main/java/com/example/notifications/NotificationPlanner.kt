package com.example.notifications

import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.NotificationCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.localization.localizedLabel
import com.example.ui.components.NavRoutes
import com.example.utils.Formatters
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class ScheduledNotificationItem(
    val dedupKey: String,
    val notificationId: Int,
    val category: NotificationCategory,
    val title: String,
    val body: String,
    val triggerAtMillis: Long,
    val targetRoute: String,
    val targetEntityId: Long? = null
)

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

    private const val DAY_MILLIS = 86_400_000L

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
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return TimeUnit.MILLISECONDS.toDays(cal.timeInMillis)
    }

    fun startOfDay(millis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun atHourOfDay(millis: Long, hourOfDay: Int): Long {
        val safeHour = hourOfDay.coerceIn(0, 23)
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, safeHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun resolveTaskTriggerMillis(dueDateMillis: Long, defaultHour: Int): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = dueDateMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        return if (hour == 0 && minute == 0 && second == 0) {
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
        nowMillis: Long
    ): NotificationPlan {
        if (!settings.notificationsEnabled) {
            return NotificationPlan(emptyList(), emptyList())
        }

        val items = mutableListOf<ScheduledNotificationItem>()
        val todayStart = startOfDay(nowMillis)
        val todayDay = dayEpoch(nowMillis)
        val reminderHour = settings.reminderHourOfDay.coerceIn(0, 23)
        val currency = settings.currencySymbol
        val lang = settings.languageCode
        val isEn = lang == "en"
        val propertyById = properties.associateBy { it.id }

        // 1. Rent & Payment Dues (Upcoming, Due Today, Overdue)
        if (settings.notifyRentDue) {
            val leadDays = settings.rentReminderDaysBefore.coerceIn(0, 14)
            payments.asSequence()
                .filter { it.statusEnum != PaymentStatus.PAID }
                .forEach { payment ->
                    val dueDayStart = startOfDay(payment.dueDateMillis)
                    val dueDayEpoch = dayEpoch(payment.dueDateMillis)
                    val unitTag = payment.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                        if (isEn) " • Unit $it" else " • وحدة $it"
                    } ?: ""
                    val propTag = payment.propertyNameSnapshot.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    val formattedAmount = Formatters.formatAmount(payment.amount, currency)
                    val formattedDueDate = Formatters.formatDate(payment.dueDateMillis)
                    val categoryLabel = payment.categoryEnum.localizedLabel(lang)

                    // Overdue check (status marked OVERDUE OR calendar day is strictly before today)
                    if (payment.statusEnum == PaymentStatus.OVERDUE || dueDayStart < todayStart) {
                        val daysOverdue = ((todayStart - dueDayStart) / DAY_MILLIS).coerceAtLeast(1)
                        val overdueBucket = (daysOverdue - 1) / 3
                        val key = "pay_overdue_${payment.id}_b$overdueBucket"
                        val nextBucketDayStart = dueDayStart + ((overdueBucket + 1) * 3 + 1) * DAY_MILLIS
                        val trigger = if (payment.statusEnum == PaymentStatus.OVERDUE || daysOverdue >= 1) {
                            minOf(nowMillis, atHourOfDay(todayStart, reminderHour).let { if (it > nowMillis) nowMillis else it })
                        } else {
                            atHourOfDay(todayStart, reminderHour)
                        }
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
                                targetRoute = NavRoutes.FINANCIALS,
                                targetEntityId = payment.id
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
                                targetRoute = NavRoutes.FINANCIALS,
                                targetEntityId = payment.id
                            )
                        )
                    } else {
                        // Upcoming advance reminder
                        if (leadDays > 0) {
                            val upcomingMillis = payment.dueDateMillis - leadDays * DAY_MILLIS
                            val upcomingDayStart = startOfDay(upcomingMillis)
                            if (upcomingDayStart in todayStart until dueDayStart) {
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
                                        targetRoute = NavRoutes.FINANCIALS,
                                        targetEntityId = payment.id
                                    )
                                )
                            } else if (upcomingDayStart > todayStart) {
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
                                        targetRoute = NavRoutes.FINANCIALS,
                                        targetEntityId = payment.id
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
                                targetRoute = NavRoutes.FINANCIALS,
                                targetEntityId = payment.id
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
                    val leaseEndDayStart = startOfDay(tenant.leaseEndMillis)
                    val leaseEndDayEpoch = dayEpoch(tenant.leaseEndMillis)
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

                    if (leaseEndDayStart < todayStart) {
                        val daysExpired = ((todayStart - leaseEndDayStart) / DAY_MILLIS).coerceAtLeast(1)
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
                                targetEntityId = tenant.id
                            )
                        )
                    } else {
                        val daysRemaining = ((leaseEndDayStart - todayStart) / DAY_MILLIS).toInt()
                        // Pick milestones that are >= today OR already missed within active lead window
                        val nextOrCurrentMilestones = candidateMilestones.filter { milestone ->
                            val triggerDayStart = leaseEndDayStart - milestone * DAY_MILLIS
                            triggerDayStart >= todayStart || daysRemaining <= milestone
                        }
                        // Post the tightest already-due milestone immediately once, and schedule future milestones
                        val alreadyDueMilestone = nextOrCurrentMilestones
                            .filter { leaseEndDayStart - it * DAY_MILLIS <= todayStart }
                            .minOrNull()

                        if (alreadyDueMilestone != null) {
                            val key = "contract_${tenant.id}_${alreadyDueMilestone}d_$leaseEndDayEpoch"
                            val triggerDayStart = leaseEndDayStart - alreadyDueMilestone * DAY_MILLIS
                            val triggerMillis = if (triggerDayStart < todayStart) {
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
                                    targetEntityId = tenant.id
                                )
                            )
                        }

                        // Future upcoming milestones
                        nextOrCurrentMilestones
                            .filter { leaseEndDayStart - it * DAY_MILLIS > todayStart }
                            .forEach { milestone ->
                                val triggerDayStart = leaseEndDayStart - milestone * DAY_MILLIS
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
                                        targetEntityId = tenant.id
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
                    val dueDayStart = startOfDay(task.dueDateMillis)
                    val dueDayEpoch = dayEpoch(task.dueDateMillis)
                    val notesLine = task.notes.trim().takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                    val taskCatLabel = task.categoryEnum.localizedLabel(lang)
                    if (dueDayStart < todayStart) {
                        val daysOverdue = ((todayStart - dueDayStart) / DAY_MILLIS).coerceAtLeast(1)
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
                    val expenseDayStart = startOfDay(expense.dateMillis)
                    val expenseDayEpoch = dayEpoch(expense.dateMillis)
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
                    val triggerMillis = if (expenseDayStart <= todayStart) {
                        minOf(nowMillis, atHourOfDay(todayStart, reminderHour))
                    } else {
                        atHourOfDay(expenseDayStart, reminderHour)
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
