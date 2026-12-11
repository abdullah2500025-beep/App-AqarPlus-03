package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.util.Calendar
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.ContactExportTemplateEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TemplateCategory
import com.example.data.local.TenantEntity
import com.example.domain.contacts.ContactExportEngine
import com.example.ui.MainUiState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldSwitchColors
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.ReportExporter

private data class AutoCalendarEvent(
    val id: String,
    val title: String,
    val subtitle: String,
    val dateMillis: Long,
    val badge: String,
    val badgeColor: Color
)

private fun dayKeyOf(millis: Long): Triple<Int, Int, Int> {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
}

@Composable
fun CalendarTasksScreen(
    uiState: MainUiState,
    onSaveTask: (TaskEventEntity) -> Unit,
    onToggleTask: (TaskEventEntity) -> Unit,
    onDeleteTask: (TaskEventEntity) -> Unit,
    isRouteActive: Boolean = true
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val currency = uiState.settings.currencySymbol
    var showTaskSheet by remember { mutableStateOf(false) }

    val todayCal = remember { Calendar.getInstance() }
    val todayKey = remember {
        Triple(todayCal.get(Calendar.YEAR), todayCal.get(Calendar.MONTH), todayCal.get(Calendar.DAY_OF_MONTH))
    }
    var displayedYear by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(todayCal.get(Calendar.MONTH)) }
    var selectedDay by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    val listState = rememberLazyListState()

    val autoEvents = remember(uiState.payments, uiState.tenants, uiState.balanceResolution, colors, lang) {
        val list = mutableListOf<AutoCalendarEvent>()
        val now = System.currentTimeMillis()
        val ninetyDays = 90L * 86_400_000L

        uiState.payments.filter { uiState.isCollectibleOpenClaim(it) }.forEach { pay ->
            list.add(
                AutoCalendarEvent(
                    id = "pay_${pay.id}",
                    title = lLang(lang, "تحصيل: ${pay.tenantNameSnapshot}", "Collection: ${pay.tenantNameSnapshot}"),
                    subtitle = "${Formatters.formatAmount(uiState.resolvedClaimAmount(pay), currency)} • ${pay.categoryEnum.localizedLabel(lang)}",
                    dateMillis = pay.dueDateMillis,
                    badge = pay.statusEnum.localizedLabel(lang),
                    badgeColor = if (pay.statusEnum == PaymentStatus.OVERDUE) colors.error else colors.tertiary
                )
            )
        }

        uiState.tenants.filter { it.isActive && it.leaseEndMillis - now <= ninetyDays }.forEach { t ->
            list.add(
                AutoCalendarEvent(
                    id = "lease_${t.id}",
                    title = lLang(lang, "انتهاء عقد: ${t.fullName}", "Lease Expiry: ${t.fullName}"),
                    subtitle = lLang(lang, "الجوال: ${t.primaryPhone}", "Phone: ${t.primaryPhone}"),
                    dateMillis = t.leaseEndMillis,
                    badge = lLang(lang, "تجديد عقد", "Lease Renewal"),
                    badgeColor = colors.primaryAccent
                )
            )
        }
        list.sortedBy { it.dateMillis }
    }

    val taskDayKeys = remember(uiState.tasks) { uiState.tasks.map { dayKeyOf(it.dueDateMillis) }.toSet() }
    val paymentDayKeys = remember(uiState.payments, uiState.balanceResolution) {
        uiState.payments.filter { uiState.isCollectibleOpenClaim(it) }.map { dayKeyOf(it.dueDateMillis) }.toSet()
    }
    val leaseDayKeys = remember(uiState.tenants) {
        uiState.tenants.filter { it.isActive }.map { dayKeyOf(it.leaseEndMillis) }.toSet()
    }

    val displayedTasks = remember(uiState.tasks, selectedDay) {
        if (selectedDay == null) uiState.tasks
        else uiState.tasks.filter { dayKeyOf(it.dueDateMillis) == selectedDay }
    }
    val displayedAutoEvents = remember(autoEvents, selectedDay) {
        if (selectedDay == null) autoEvents
        else autoEvents.filter { dayKeyOf(it.dateMillis) == selectedDay }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.primaryAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("التقويم والمهام العقارية", "Calendar & Property Tasks"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            tr(
                                "${uiState.tasks.count { !it.isCompleted }} مهام نشطة • ${autoEvents.size} استحقاق مجدول",
                                "${uiState.tasks.count { !it.isCompleted }} active tasks • ${autoEvents.size} scheduled events"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                    Button(
                        onClick = { showTaskSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.testTag("add_calendar_task_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("مهمة جديدة", "New Task"), color = colors.onPrimary)
                    }
                }
            }
        }

        // Interactive Monthly Calendar Grid
        item {
            MonthlyCalendarGrid(
                year = displayedYear,
                month = displayedMonth,
                todayKey = todayKey,
                selectedDay = selectedDay,
                taskDayKeys = taskDayKeys,
                paymentDayKeys = paymentDayKeys,
                leaseDayKeys = leaseDayKeys,
                onPrevMonth = {
                    if (displayedMonth == 0) {
                        displayedMonth = 11
                        displayedYear -= 1
                    } else {
                        displayedMonth -= 1
                    }
                },
                onNextMonth = {
                    if (displayedMonth == 11) {
                        displayedMonth = 0
                        displayedYear += 1
                    } else {
                        displayedMonth += 1
                    }
                },
                onTodayClick = {
                    displayedYear = todayKey.first
                    displayedMonth = todayKey.second
                    selectedDay = todayKey
                },
                onSelectDay = { dayKey ->
                    selectedDay = if (selectedDay == dayKey) null else dayKey
                }
            )
        }

        if (selectedDay != null) {
            item {
                val (y, m, d) = selectedDay!!
                val months = Formatters.monthNames(lang == "en")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.primaryAccent.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr(
                                "عرض مهام واستحقاقات يوم $d ${months[m]} $y",
                                "Tasks & dues for ${months[m]} $d, $y"
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primaryAccent
                        )
                        TextButton(onClick = { selectedDay = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("عرض الكل", "Show All"), color = colors.primaryAccent)
                        }
                    }
                }
            }
        }

        item {
            Text(
                tr("قائمة المهام والتذكيرات (${displayedTasks.size})", "Tasks & Reminders (${displayedTasks.size})"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
        }

        if (displayedTasks.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.EventNote,
                    title = if (selectedDay == null) tr("لا توجد مهام مسجلة", "No tasks recorded") else tr("لا توجد مهام في هذا اليوم", "No tasks on this day"),
                    subtitle = tr(
                        "أضف مهام المعاينات أو الصيانة أو متابعات التحصيل لترتيب جدول أعمالك.",
                        "Add viewing, maintenance, or collection follow-up tasks to organize your schedule."
                    ),
                    actionLabel = tr("إضافة مهمة", "Add Task"),
                    onActionClick = { showTaskSheet = true }
                )
            }
        } else {
            items(displayedTasks, key = { it.id }) { task ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = task.isCompleted,
                            onCheckedChange = { onToggleTask(task) },
                            colors = CheckboxDefaults.colors(checkedColor = colors.primary, checkmarkColor = colors.onPrimary)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleMedium,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                color = if (task.isCompleted) colors.textMuted else colors.textPrimary
                            )
                            Text(
                                text = "${task.categoryEnum.localizedLabel(lang)} • ${Formatters.formatDate(task.dueDateMillis)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            if (task.notes.isNotBlank()) {
                                Text(task.notes, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            }
                        }
                        IconButton(
                            onClick = {
                                val launched = ReportExporter.syncTaskToGoogleCalendar(
                                    context = context,
                                    title = task.title,
                                    description = buildString {
                                        append(task.categoryEnum.localizedLabel(lang))
                                        if (task.notes.isNotBlank()) {
                                            append("\n")
                                            append(task.notes)
                                        }
                                    },
                                    startMillis = task.dueDateMillis
                                )
                                if (!launched) {
                                    Toast.makeText(
                                        context,
                                        lLang(lang, "لا يوجد تطبيق تقويم متاح على الجهاز", "No calendar app available on device"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.testTag("sync_task_google_calendar_${task.id}")
                        ) {
                            Icon(
                                Icons.Rounded.EventAvailable,
                                contentDescription = tr("مزامنة مع تقويم Google", "Sync with Google Calendar"),
                                tint = colors.primaryAccent
                            )
                        }
                        IconButton(onClick = { onDeleteTask(task) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error)
                        }
                    }
                }
            }
        }

        item {
            Text(
                tr("أجندة الاستحقاقات والعقود (${displayedAutoEvents.size})", "Dues & Leases Agenda (${displayedAutoEvents.size})"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
        }

        if (displayedAutoEvents.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.successBg,
                    border = BorderStroke(1.dp, colors.successBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (selectedDay == null) {
                                tr("لا توجد استحقاقات مالية معلقة أو عقود قريبة الانتهاء", "No pending dues or expiring leases")
                            } else {
                                tr("لا توجد استحقاقات أو عقود منتهية في هذا اليوم", "No dues or expiring leases on this day")
                            },
                            color = colors.successText
                        )
                    }
                }
            }
        } else {
            items(displayedAutoEvents, key = { it.id }) { ev ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = ev.badgeColor, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(ev.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text("${ev.subtitle} • ${Formatters.formatDate(ev.dateMillis)}", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    val launched = ReportExporter.syncTaskToGoogleCalendar(
                                        context = context,
                                        title = ev.title,
                                        description = ev.subtitle,
                                        startMillis = ev.dateMillis
                                    )
                                    if (!launched) {
                                        Toast.makeText(
                                            context,
                                            lLang(lang, "لا يوجد تطبيق تقويم متاح على الجهاز", "No calendar app available on device"),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.EventAvailable,
                                    contentDescription = tr("إضافة إلى تقويم Google", "Add to Google Calendar"),
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            StatusPill(
                                text = ev.badge,
                                containerColor = ev.badgeColor.copy(alpha = 0.12f),
                                contentColor = ev.badgeColor
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showTaskSheet) {
        val initialMillis = selectedDay?.let { (y, m, d) ->
            Calendar.getInstance().apply { set(y, m, d, 9, 0, 0) }.timeInMillis
        } ?: System.currentTimeMillis()
        TaskFormSheet(
            initialDateMillis = initialMillis,
            onDismiss = { showTaskSheet = false },
            onSave = { task ->
                onSaveTask(task)
                showTaskSheet = false
            }
        )
    }
}

@Composable
private fun MonthlyCalendarGrid(
    year: Int,
    month: Int,
    todayKey: Triple<Int, Int, Int>,
    selectedDay: Triple<Int, Int, Int>?,
    taskDayKeys: Set<Triple<Int, Int, Int>>,
    paymentDayKeys: Set<Triple<Int, Int, Int>>,
    leaseDayKeys: Set<Triple<Int, Int, Int>>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onTodayClick: () -> Unit,
    onSelectDay: (Triple<Int, Int, Int>) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val months = Formatters.monthNames(lang == "en")
    val cal = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Align with Saturday-first week: Calendar.SATURDAY = 7 -> offset 0, SUNDAY=1 -> 1 ... FRIDAY=6 -> 6
    val firstDayOfWeekOffset = (cal.get(Calendar.DAY_OF_WEEK) % 7)
    val totalCells = ((firstDayOfWeekOffset + daysInMonth + 6) / 7) * 7
    val weeks = (0 until totalCells).chunked(7)
    val weekHeaders = if (lang == "en") {
        listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")
    } else {
        listOf("سبت", "أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة")
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_month_grid")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevMonth, modifier = Modifier.size(36.dp).testTag("calendar_prev_month")) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = tr("الشهر السابق", "Previous Month"), tint = colors.primaryAccent)
                    }
                    Text(
                        text = "${months[month]} $year",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp).testTag("calendar_next_month")) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = tr("الشهر التالي", "Next Month"), tint = colors.primaryAccent)
                    }
                }
                TextButton(onClick = onTodayClick) {
                    Text(tr("اليوم", "Today"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                weekHeaders.forEach { header ->
                    Text(
                        text = header,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            weeks.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    week.forEach { cellIdx ->
                        val dayNum = cellIdx - firstDayOfWeekOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val key = Triple(year, month, dayNum)
                            val isToday = key == todayKey
                            val isSelected = key == selectedDay
                            val hasTask = key in taskDayKeys
                            val hasPayment = key in paymentDayKeys
                            val hasLease = key in leaseDayKeys

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    isSelected -> colors.primary
                                    isToday -> colors.primaryAccent.copy(alpha = 0.12f)
                                    else -> Color.Transparent
                                },
                                border = if (isToday && !isSelected) BorderStroke(1.dp, colors.primaryAccent) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectDay(key) }
                                    .testTag("calendar_day_${year}_${month}_$dayNum")
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) colors.onPrimary else colors.textPrimary
                                    )
                                    if (hasTask || hasPayment || hasLease) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (hasTask) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) colors.onPrimary else colors.primaryAccent)
                                                )
                                            }
                                            if (hasPayment) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) colors.onPrimary else colors.error)
                                                )
                                            }
                                            if (hasLease) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) colors.onPrimary else colors.tertiary)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(44.dp))
                        }
                    }
                }
            }

            // Legend row
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalendarLegendDot(tr("مهام", "Tasks"), colors.primaryAccent)
                CalendarLegendDot(tr("دفعات مستحقة", "Due Payments"), colors.error)
                CalendarLegendDot(tr("انتهاء عقود", "Lease Expiries"), colors.tertiary)
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(label: String, color: Color) {
    val colors = AppColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskFormSheet(
    initialDateMillis: Long = System.currentTimeMillis(),
    onDismiss: () -> Unit,
    onSave: (TaskEventEntity) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(TaskCategory.GENERAL) }
    var dueDateMillis by remember(initialDateMillis) { mutableStateOf(initialDateMillis) }
    var notes by remember { mutableStateOf("") }
    var syncWithGoogleCalendar by remember { mutableStateOf(true) }
    var showDatePicker by remember { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(tr("إضافة مهمة / موعد جديد", "Add Task / Appointment"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

            EmeraldTextField(
                value = title,
                onValueChange = { title = it },
                label = tr("عنوان المهمة أو الموعد", "Task or Event Title"),
                placeholder = tr("مثال: معاينة شقة 201 أو متابعة سداد", "e.g., Inspect Apt 201 or payment follow-up"),
                required = true,
                imeAction = ImeAction.Next,
                focusRequester = titleFocus,
                nextFocusRequester = notesFocus,
                testTag = "task_title_input"
            )

            EmeraldDropdownSelector(
                label = tr("التصنيف", "Category"),
                selectedText = category.localizedLabel(lang),
                options = TaskCategory.entries,
                optionLabel = { it.localizedLabel(lang) },
                onSelect = { category = it },
                leadingIcon = Icons.Rounded.EventNote
            )

            DatePickerField(
                label = tr("تاريخ الموعد", "Due Date"),
                dateMillis = dueDateMillis,
                onClick = { showDatePicker = true }
            )

            EmeraldTextField(
                value = notes,
                onValueChange = { notes = it },
                label = tr("ملاحظات", "Notes"),
                placeholder = tr("تفاصيل إضافية...", "Additional details..."),
                imeAction = ImeAction.Done,
                focusRequester = notesFocus,
                singleLine = false,
                testTag = "task_notes_input"
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.successBg,
                border = BorderStroke(1.dp, colors.successBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = colors.successText,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            tr("تذكير محلي تلقائي على الجهاز", "Automatic Local Device Reminder"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.successText
                        )
                        Text(
                            tr(
                                "سيتم جدولة إشعار محلي للمهمة بتاريخ ${Formatters.formatDate(dueDateMillis)} ويعمل حتى عند إغلاق التطبيق",
                                "A local notification is scheduled for ${Formatters.formatDate(dueDateMillis)} even when the app is closed"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (syncWithGoogleCalendar) colors.primaryAccent.copy(alpha = 0.08f) else colors.canvasBg,
                border = BorderStroke(
                    1.dp,
                    if (syncWithGoogleCalendar) colors.primaryAccent.copy(alpha = 0.35f) else colors.border
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { syncWithGoogleCalendar = !syncWithGoogleCalendar }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Rounded.EventAvailable,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                tr("مزامنة مع تقويم Google", "Sync with Google Calendar"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                tr(
                                    "فتح تقويم Google تلقائياً لتفعيل إشعار وتذكير إضافي",
                                    "Open Google Calendar automatically to add an extra reminder"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = syncWithGoogleCalendar,
                        onCheckedChange = { syncWithGoogleCalendar = it },
                        colors = emeraldSwitchColors(),
                        modifier = Modifier.testTag("task_sync_google_calendar_switch")
                    )
                }
            }

            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        val trimmedTitle = title.trim()
                        val trimmedNotes = notes.trim()
                        val entity = TaskEventEntity(
                            title = trimmedTitle,
                            category = category.name,
                            dueDateMillis = dueDateMillis,
                            notes = trimmedNotes
                        )
                        onSave(entity)
                        if (syncWithGoogleCalendar) {
                            val launched = ReportExporter.syncTaskToGoogleCalendar(
                                context = context,
                                title = trimmedTitle,
                                description = buildString {
                                    append(category.localizedLabel(lang))
                                    if (trimmedNotes.isNotBlank()) {
                                        append("\n")
                                        append(trimmedNotes)
                                    }
                                },
                                startMillis = dueDateMillis
                            )
                            if (!launched) {
                                Toast.makeText(
                                    context,
                                    lLang(lang, "تعذر فتح تطبيق تقويم Google", "Unable to open Google Calendar"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_task_button")
            ) {
                Text(
                    if (syncWithGoogleCalendar) tr("حفظ ومزامنة مع تقويم Google", "Save & Sync with Google Calendar")
                    else tr("حفظ في التقويم والمهام", "Save to Calendar & Tasks"),
                    color = colors.onPrimary
                )
            }
    }

    if (showDatePicker) {
        EmeraldDatePickerDialog(
            title = tr("تاريخ الموعد / المهمة", "Task / Appointment Date"),
            initialDateMillis = dueDateMillis,
            hourOfDay = 9,
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedMillis ->
                dueDateMillis = pickedMillis
                showDatePicker = false
            }
        )
    }
}

@Composable
fun CommunicationTemplatesScreen(
    uiState: MainUiState,
    onSaveTemplate: (CommunicationTemplateEntity) -> Unit,
    onDeleteTemplate: (CommunicationTemplateEntity) -> Unit,
    isRouteActive: Boolean = true,
    onSaveContactExportTemplate: (ContactExportTemplateEntity) -> Unit = {},
    onSetDefaultContactExportTemplate: (Long) -> Unit = {},
    onDuplicateContactExportTemplate: (ContactExportTemplateEntity) -> Unit = {},
    onDeleteContactExportTemplate: (ContactExportTemplateEntity) -> Unit = {}
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val currency = uiState.settings.currencySymbol

    var selectedTenant by remember(uiState.tenants) { mutableStateOf(uiState.tenants.firstOrNull()) }
    var editingTemplate by remember { mutableStateOf<CommunicationTemplateEntity?>(null) }
    var showTemplateSheet by remember { mutableStateOf(false) }
    var editingContactTemplate by remember { mutableStateOf<ContactExportTemplateEntity?>(null) }
    var showContactTemplateEditor by remember { mutableStateOf(false) }
    var pendingDeleteContactTemplate by remember { mutableStateOf<ContactExportTemplateEntity?>(null) }
    val listState = rememberLazyListState()
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive

    val contactPreviewContext = remember(
        selectedTenant,
        uiState.properties,
        uiState.units,
        uiState.paymentSchedules,
        uiState.personUnitRoles,
        currency,
        lang
    ) {
        val t = selectedTenant
        if (t == null) {
            ContactExportEngine.sampleContext(lang, currency)
        } else {
            ContactExportEngine.resolveTenantContexts(
                tenant = t,
                properties = uiState.properties,
                units = uiState.units,
                paymentSchedules = uiState.paymentSchedules,
                personUnitRoles = uiState.personUnitRoles,
                currencySymbol = currency
            ).defaultSelectedOption
        }
    }

    fun renderTemplate(body: String, tenant: TenantEntity?): String {
        if (tenant == null) return body
        val propName = uiState.properties.find { it.id == tenant.propertyId }?.name ?: lLang(lang, "العقار", "Property")
        val unitNum = uiState.units.find { it.id == tenant.unitId }?.unitNumber ?: "-"
        return body
            .replace("{الاسم}", tenant.fullName)
            .replace("{name}", tenant.fullName)
            .replace("{العقار}", propName)
            .replace("{property}", propName)
            .replace("{الوحدة}", unitNum)
            .replace("{unit}", unitNum)
            .replace("{المبلغ}", Formatters.formatAmount(tenant.rentAmount, currency))
            .replace("{amount}", Formatters.formatAmount(tenant.rentAmount, currency))
    }

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.tenants.isNotEmpty()) {
            item(key = "templates_tenant_preview_selector") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EmeraldDropdownSelector(
                            label = tr("معاينة النماذج والقوالب باسم المستأجر", "Preview Templates for Tenant"),
                            selectedText = selectedTenant?.fullName ?: tr("بيانات نموذجية بدون مستأجر", "Sample data without tenant"),
                            options = listOf<TenantEntity?>(null) + uiState.tenants,
                            optionLabel = { t ->
                                if (t == null) lLang(lang, "بيانات نموذجية / خام", "Sample / raw template")
                                else "${t.fullName} (${t.primaryPhone})"
                            },
                            onSelect = { selectedTenant = it },
                            leadingIcon = Icons.Rounded.Person
                        )
                    }
                }
            }
        }

        contactExportTemplatesSection(
            templates = uiState.contactExportTemplates,
            previewContext = contactPreviewContext,
            lang = lang,
            onAddTemplate = {
                editingContactTemplate = null
                showContactTemplateEditor = true
            },
            onEditTemplate = { tpl ->
                editingContactTemplate = tpl
                showContactTemplateEditor = true
            },
            onDuplicateTemplate = onDuplicateContactExportTemplate,
            onSetDefaultTemplate = { tpl -> onSetDefaultContactExportTemplate(tpl.id) },
            onRequestDeleteTemplate = { tpl -> pendingDeleteContactTemplate = tpl }
        )

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("قوالب التواصل السريع", "Quick Communication Templates"), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text(
                                tr(
                                    "اختر المستأجر لتعبئة القالب تلقائياً وإرساله عبر واتساب أو الإيميل",
                                    "Select a tenant to auto-fill variables and send via WhatsApp or Email"
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                        }
                        Button(
                            onClick = {
                                editingTemplate = null
                                showTemplateSheet = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.testTag("add_template_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("قالب جديد", "New Template"), color = colors.onPrimary)
                        }
                    }
                }
            }
        }

        if (uiState.communicationTemplates.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Forum,
                    title = tr("لا توجد قوالب تواصل", "No communication templates"),
                    subtitle = tr(
                        "أنشئ قوالب جاهزة لتذكير الإيجارات أو التجديد أو إشعارات الصيانة.",
                        "Create ready templates for rent reminders, renewals, or maintenance notices."
                    ),
                    actionLabel = tr("إضافة قالب", "Add Template"),
                    onActionClick = {
                        editingTemplate = null
                        showTemplateSheet = true
                    }
                )
            }
        } else {
            items(uiState.communicationTemplates, key = { it.id }) { tpl ->
                val resolvedMessage = renderTemplate(tpl.body, selectedTenant)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tpl.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            StatusPill(
                                text = tpl.categoryEnum.localizedLabel(lang),
                                containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                contentColor = colors.primaryAccent
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = resolvedMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    ReportExporter.shareTextToWhatsApp(
                                        context = context,
                                        message = resolvedMessage,
                                        targetPhone = selectedTenant?.primaryPhone ?: ""
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                WhatsAppIcon(contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("واتساب", "WhatsApp"), color = colors.onPrimary)
                            }
                            OutlinedButton(
                                onClick = {
                                    ReportExporter.shareViaEmail(
                                        context = context,
                                        subject = tpl.title,
                                        body = resolvedMessage
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("إيميل", "Email"), color = colors.textPrimary)
                            }
                            IconButton(onClick = { clipboard.setText(AnnotatedString(resolvedMessage)) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = tr("نسخ", "Copy"), tint = colors.primaryAccent)
                            }
                            IconButton(onClick = {
                                editingTemplate = tpl
                                showTemplateSheet = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = tr("تعديل", "Edit"), tint = colors.primaryAccent)
                            }
                            IconButton(onClick = { onDeleteTemplate(tpl) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
    }

    if (showTemplateSheet) {
        TemplateFormSheet(
            existing = editingTemplate,
            onDismiss = { showTemplateSheet = false },
            onSave = { tpl ->
                onSaveTemplate(tpl)
                showTemplateSheet = false
            }
        )
    }

    if (showContactTemplateEditor) {
        ContactExportTemplateEditorSheet(
            existing = editingContactTemplate,
            previewContext = contactPreviewContext,
            onDismiss = { showContactTemplateEditor = false },
            onSave = { tpl ->
                onSaveContactExportTemplate(tpl)
                showContactTemplateEditor = false
            }
        )
    }

    pendingDeleteContactTemplate?.let { target ->
        ContactTemplateDeleteDialog(
            template = target,
            onDismiss = { pendingDeleteContactTemplate = null },
            onConfirmDelete = {
                pendingDeleteContactTemplate = null
                onDeleteContactExportTemplate(target)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateFormSheet(
    existing: CommunicationTemplateEntity?,
    onDismiss: () -> Unit,
    onSave: (CommunicationTemplateEntity) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var category by remember { mutableStateOf(existing?.categoryEnum ?: TemplateCategory.CUSTOM) }
    var body by remember { mutableStateOf(existing?.body ?: lLang(lang, "السلام عليكم {الاسم}، ", "Hello {name}, ")) }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(
                text = if (existing == null) tr("إضافة قالب تواصل جديد", "Add Communication Template") else tr("تعديل قالب التواصل", "Edit Communication Template"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = title,
                onValueChange = { title = it },
                label = tr("عنوان القالب", "Template Title"),
                placeholder = tr("مثال: إشعار سداد شهري", "e.g., Monthly Rent Notice"),
                required = true,
                imeAction = ImeAction.Next,
                focusRequester = titleFocus,
                nextFocusRequester = bodyFocus
            )

            EmeraldDropdownSelector(
                label = tr("الفئة", "Category"),
                selectedText = category.localizedLabel(lang),
                options = TemplateCategory.entries,
                optionLabel = { it.localizedLabel(lang) },
                onSelect = { category = it },
                leadingIcon = Icons.Rounded.ReceiptLong
            )

            Text(
                text = tr(
                    "المتغيرات المتاحة: {الاسم} ، {العقار} ، {الوحدة} ، {المبلغ}",
                    "Available placeholders: {name}, {property}, {unit}, {amount}"
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colors.primaryAccent
            )

            EmeraldTextField(
                value = body,
                onValueChange = { body = it },
                label = tr("نص الرسالة", "Message Body"),
                placeholder = tr("اكتب نص القالب...", "Write template message..."),
                required = true,
                imeAction = ImeAction.Done,
                focusRequester = bodyFocus,
                singleLine = false
            )

            Button(
                onClick = {
                    if (title.isNotBlank() && body.isNotBlank()) {
                        onSave(
                            CommunicationTemplateEntity(
                                id = existing?.id ?: 0L,
                                title = title.trim(),
                                category = category.name,
                                body = body.trim(),
                                createdAt = existing?.createdAt ?: System.currentTimeMillis()
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(tr("حفظ القالب", "Save Template"), color = colors.onPrimary)
            }
    }
}
