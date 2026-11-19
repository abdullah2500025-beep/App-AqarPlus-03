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
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.local.PaymentStatus
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TemplateCategory
import com.example.domain.payments.PaymentScheduleEngine
import com.example.data.local.TenantEntity
import com.example.ui.MainUiState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.theme.AppColors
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

private val arabicMonths = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)

@Composable
fun CalendarTasksScreen(
    uiState: MainUiState,
    onSaveTask: (TaskEventEntity) -> Unit,
    onToggleTask: (TaskEventEntity) -> Unit,
    onDeleteTask: (TaskEventEntity) -> Unit
) {
    val colors = AppColors.current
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

    val autoEvents = remember(uiState.payments, uiState.tenants) {
        val list = mutableListOf<AutoCalendarEvent>()
        val now = System.currentTimeMillis()
        val ninetyDays = 90L * 86_400_000L

        uiState.payments.filter { !it.isCancelled && !it.isPaidInFull && it.effectiveRemainingAmount > 0.0 }.forEach { pay ->
            val isOverdue = PaymentScheduleEngine.isPaymentOverdue(pay, now)
            list.add(
                AutoCalendarEvent(
                    id = "pay_${pay.id}",
                    title = "تحصيل: ${pay.tenantNameSnapshot}",
                    subtitle = "${Formatters.formatAmount(pay.effectiveRemainingAmount, currency)} • ${pay.categoryEnum.arabicLabel}",
                    dateMillis = pay.dueDateMillis,
                    badge = pay.statusEnum.arabicLabel,
                    badgeColor = when {
                        isOverdue -> Color(0xFFDC2626)
                        pay.statusEnum == PaymentStatus.PARTIALLY_PAID -> Color(0xFF0E7490)
                        pay.statusEnum == PaymentStatus.DUE -> Color(0xFFD97706)
                        else -> Color(0xFF475569)
                    }
                )
            )
        }

        uiState.tenants.filter { it.isActive && it.leaseEndMillis - now <= ninetyDays }.forEach { t ->
            list.add(
                AutoCalendarEvent(
                    id = "lease_${t.id}",
                    title = "انتهاء عقد: ${t.fullName}",
                    subtitle = "الجوال: ${t.primaryPhone}",
                    dateMillis = t.leaseEndMillis,
                    badge = "تجديد عقد",
                    badgeColor = Color(0xFF146342)
                )
            )
        }
        list.sortedBy { it.dateMillis }
    }

    val taskDayKeys = remember(uiState.tasks) { uiState.tasks.map { dayKeyOf(it.dueDateMillis) }.toSet() }
    val paymentDayKeys = remember(uiState.payments) {
        uiState.payments.filter { !it.isCancelled && !it.isPaidInFull && it.effectiveRemainingAmount > 0.0 }.map { dayKeyOf(it.dueDateMillis) }.toSet()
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
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("التقويم والمهام العقارية", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            "${uiState.tasks.count { !it.isCompleted }} مهام نشطة • ${autoEvents.size} استحقاق مجدول",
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
                        Text("مهمة جديدة", color = colors.onPrimary)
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
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.primary.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "عرض مهام واستحقاقات يوم $d ${arabicMonths[m]} $y",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary
                        )
                        TextButton(onClick = { selectedDay = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("عرض الكل", color = colors.primary)
                        }
                    }
                }
            }
        }

        item {
            Text("قائمة المهام والتذكيرات (${displayedTasks.size})", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
        }

        if (displayedTasks.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.EventNote,
                    title = if (selectedDay == null) "لا توجد مهام مسجلة" else "لا توجد مهام في هذا اليوم",
                    subtitle = "أضف مهام المعاينات أو الصيانة أو متابعات التحصيل لترتيب جدول أعمالك.",
                    actionLabel = "إضافة مهمة",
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
                            colors = CheckboxDefaults.colors(checkedColor = colors.primary)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleMedium,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                color = if (task.isCompleted) colors.textMuted else colors.textPrimary
                            )
                            Text(
                                text = "${task.categoryEnum.arabicLabel} • ${Formatters.formatDate(task.dueDateMillis)}",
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
                                        append(task.categoryEnum.arabicLabel)
                                        if (task.notes.isNotBlank()) {
                                            append("\n")
                                            append(task.notes)
                                        }
                                    },
                                    startMillis = task.dueDateMillis
                                )
                                if (!launched) {
                                    Toast.makeText(context, "لا يوجد تطبيق تقويم متاح على الجهاز", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("sync_task_google_calendar_${task.id}")
                        ) {
                            Icon(
                                Icons.Rounded.EventAvailable,
                                contentDescription = "مزامنة مع تقويم Google",
                                tint = colors.primary
                            )
                        }
                        IconButton(onClick = { onDeleteTask(task) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = colors.error)
                        }
                    }
                }
            }
        }

        item {
            Text("أجندة الاستحقاقات والعقود (${displayedAutoEvents.size})", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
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
                            if (selectedDay == null) "لا توجد استحقاقات مالية معلقة أو عقود قريبة الانتهاء"
                            else "لا توجد استحقاقات أو عقود منتهية في هذا اليوم",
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
                                        Toast.makeText(context, "لا يوجد تطبيق تقويم متاح على الجهاز", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.EventAvailable,
                                    contentDescription = "إضافة إلى تقويم Google",
                                    tint = colors.primary,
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
    val cal = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Align with Saturday-first Arabic week: Calendar.SATURDAY = 7 -> offset 0, SUNDAY=1 -> 1 ... FRIDAY=6 -> 6
    val firstDayOfWeekOffset = (cal.get(Calendar.DAY_OF_WEEK) % 7)
    val totalCells = ((firstDayOfWeekOffset + daysInMonth + 6) / 7) * 7
    val weeks = (0 until totalCells).chunked(7)
    val weekHeaders = listOf("سبت", "أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة")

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
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "الشهر السابق", tint = colors.primary)
                    }
                    Text(
                        text = "${arabicMonths[month]} $year",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp).testTag("calendar_next_month")) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "الشهر التالي", tint = colors.primary)
                    }
                }
                TextButton(onClick = onTodayClick) {
                    Text("اليوم", color = colors.primary, fontWeight = FontWeight.Bold)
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
                                    isToday -> colors.primary.copy(alpha = 0.12f)
                                    else -> Color.Transparent
                                },
                                border = if (isToday && !isSelected) BorderStroke(1.dp, colors.primary) else null,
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
                                                        .background(if (isSelected) colors.onPrimary else colors.primary)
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
                CalendarLegendDot("مهام", colors.primary)
                CalendarLegendDot("دفعات مستحقة", colors.error)
                CalendarLegendDot("انتهاء عقود", colors.tertiary)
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
            Text("إضافة مهمة / موعد جديد", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

            EmeraldTextField(
                value = title,
                onValueChange = { title = it },
                label = "عنوان المهمة أو الموعد",
                placeholder = "مثال: معاينة شقة 201 أو متابعة سداد",
                required = true,
                imeAction = ImeAction.Next,
                focusRequester = titleFocus,
                nextFocusRequester = notesFocus,
                testTag = "task_title_input"
            )

            EmeraldDropdownSelector(
                label = "التصنيف",
                selectedText = category.arabicLabel,
                options = TaskCategory.entries,
                optionLabel = { it.arabicLabel },
                onSelect = { category = it },
                leadingIcon = Icons.Rounded.EventNote
            )

            DatePickerField(
                label = "تاريخ الموعد",
                dateMillis = dueDateMillis,
                onClick = { showDatePicker = true }
            )

            EmeraldTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "ملاحظات",
                placeholder = "تفاصيل إضافية...",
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
                            "تذكير محلي تلقائي على الجهاز",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.successText
                        )
                        Text(
                            "سيتم جدولة إشعار محلي للمهمة بتاريخ ${Formatters.formatDate(dueDateMillis)} ويعمل حتى عند إغلاق التطبيق",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (syncWithGoogleCalendar) colors.primary.copy(alpha = 0.08f) else colors.canvasBg,
                border = BorderStroke(
                    1.dp,
                    if (syncWithGoogleCalendar) colors.primary.copy(alpha = 0.35f) else colors.border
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
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                "مزامنة مع تقويم Google",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                "فتح تقويم Google تلقائياً لتفعيل إشعار وتذكير إضافي",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = syncWithGoogleCalendar,
                        onCheckedChange = { syncWithGoogleCalendar = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary
                        ),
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
                                    append(category.arabicLabel)
                                    if (trimmedNotes.isNotBlank()) {
                                        append("\n")
                                        append(trimmedNotes)
                                    }
                                },
                                startMillis = dueDateMillis
                            )
                            if (!launched) {
                                Toast.makeText(context, "تعذر فتح تطبيق تقويم Google", Toast.LENGTH_SHORT).show()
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
                    if (syncWithGoogleCalendar) "حفظ ومزامنة مع تقويم Google" else "حفظ في التقويم والمهام",
                    color = colors.onPrimary
                )
            }
    }

    if (showDatePicker) {
        EmeraldDatePickerDialog(
            title = "تاريخ الموعد / المهمة",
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
    onDeleteTemplate: (CommunicationTemplateEntity) -> Unit
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val currency = uiState.settings.currencySymbol

    var selectedTenant by remember(uiState.tenants) { mutableStateOf(uiState.tenants.firstOrNull()) }
    var editingTemplate by remember { mutableStateOf<CommunicationTemplateEntity?>(null) }
    var showTemplateSheet by remember { mutableStateOf(false) }

    fun renderTemplate(body: String, tenant: TenantEntity?): String {
        if (tenant == null) return body
        val propName = uiState.properties.find { it.id == tenant.propertyId }?.name ?: "العقار"
        val unitNum = uiState.units.find { it.id == tenant.unitId }?.unitNumber ?: "-"
        return body
            .replace("{الاسم}", tenant.fullName)
            .replace("{العقار}", propName)
            .replace("{الوحدة}", unitNum)
            .replace("{المبلغ}", Formatters.formatAmount(tenant.rentAmount, currency))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                            Text("قوالب التواصل السريع", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text("اختر المستأجر لتعبئة القالب تلقائياً وإرساله عبر واتساب أو الإيميل", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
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
                            Text("قالب جديد", color = colors.onPrimary)
                        }
                    }

                    if (uiState.tenants.isNotEmpty()) {
                        EmeraldDropdownSelector(
                            label = "معاينة وإرسال باسم المستأجر",
                            selectedText = selectedTenant?.fullName ?: "عرض عام بدون مستأجر",
                            options = listOf<TenantEntity?>(null) + uiState.tenants,
                            optionLabel = { t ->
                                if (t == null) "نص القالب الخام بدون استبدال"
                                else "${t.fullName} (${t.primaryPhone})"
                            },
                            onSelect = { selectedTenant = it },
                            leadingIcon = Icons.Rounded.Person
                        )
                    }
                }
            }
        }

        if (uiState.communicationTemplates.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Forum,
                    title = "لا توجد قوالب تواصل",
                    subtitle = "أنشئ قوالب جاهزة لتذكير الإيجارات أو التجديد أو إشعارات الصيانة.",
                    actionLabel = "إضافة قالب",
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
                                text = tpl.categoryEnum.arabicLabel,
                                containerColor = colors.primary.copy(alpha = 0.1f),
                                contentColor = colors.primary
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
                                Text("واتساب", color = colors.onPrimary)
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
                                Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("إيميل", color = colors.textPrimary)
                            }
                            IconButton(onClick = { clipboard.setText(AnnotatedString(resolvedMessage)) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ", tint = colors.primary)
                            }
                            IconButton(onClick = {
                                editingTemplate = tpl
                                showTemplateSheet = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = colors.primary)
                            }
                            IconButton(onClick = { onDeleteTemplate(tpl) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = colors.error)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateFormSheet(
    existing: CommunicationTemplateEntity?,
    onDismiss: () -> Unit,
    onSave: (CommunicationTemplateEntity) -> Unit
) {
    val colors = AppColors.current
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var category by remember { mutableStateOf(existing?.categoryEnum ?: TemplateCategory.CUSTOM) }
    var body by remember { mutableStateOf(existing?.body ?: "السلام عليكم {الاسم}، ") }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(
                text = if (existing == null) "إضافة قالب تواصل جديد" else "تعديل قالب التواصل",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = title,
                onValueChange = { title = it },
                label = "عنوان القالب",
                placeholder = "مثال: إشعار سداد شهري",
                required = true,
                imeAction = ImeAction.Next,
                focusRequester = titleFocus,
                nextFocusRequester = bodyFocus
            )

            EmeraldDropdownSelector(
                label = "الفئة",
                selectedText = category.arabicLabel,
                options = TemplateCategory.entries,
                optionLabel = { it.arabicLabel },
                onSelect = { category = it },
                leadingIcon = Icons.Rounded.ReceiptLong
            )

            Text(
                text = "المتغيرات المتاحة: {الاسم} ، {العقار} ، {الوحدة} ، {المبلغ}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.primary
            )

            EmeraldTextField(
                value = body,
                onValueChange = { body = it },
                label = "نص الرسالة",
                placeholder = "اكتب نص القالب...",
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
                Text("حفظ القالب", color = colors.onPrimary)
            }
    }
}
