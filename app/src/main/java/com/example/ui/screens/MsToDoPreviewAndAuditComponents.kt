package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PaymentCycle
import com.example.data.local.UnitPersonRole
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.migration.mstodo.ActiveTasksCountAudit
import com.example.migration.mstodo.ConflictResolutionChoice
import com.example.migration.mstodo.DraftPropertyGroup
import com.example.migration.mstodo.DraftTaskLeaseItem
import com.example.migration.mstodo.DuplicateCandidateGroup
import com.example.migration.mstodo.ExistingDuplicateAuditReport
import com.example.migration.mstodo.MsListClassification
import com.example.migration.mstodo.MsTaskRecordKind
import com.example.migration.mstodo.MsToDoDiagnosticEntry
import com.example.migration.mstodo.MsToDoUiState
import com.example.migration.mstodo.ReviewDataItem
import com.example.migration.mstodo.SyncItemAction
import com.example.migration.mstodo.UnitContextualSummary
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters

internal fun ltr(text: String): String = "\u2066$text\u2069"

internal fun arCount(count: Int, singular: String, dual: String, plural: String): String = when {
    count == 1 -> "${ltr("1")} $singular"
    count == 2 -> "${ltr("2")} $dual"
    count in 3..10 -> "${ltr(count.toString())} $plural"
    else -> "${ltr(count.toString())} $singular"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreviewStageContent(
    state: MsToDoUiState,
    onTogglePropertyIncluded: (String, Boolean) -> Unit,
    onRenameProperty: (String, String) -> Unit,
    onSetListClassification: (String, MsListClassification) -> Unit,
    onSetPropertyConflictChoice: (String, ConflictResolutionChoice) -> Unit,
    onToggleTaskIncluded: (String, String, Boolean) -> Unit,
    onUpdateTaskRecordKind: (String, String, MsTaskRecordKind) -> Unit,
    onUpdateTaskSyncAction: (String, String, SyncItemAction) -> Unit,
    onUpdateTaskRentAndCycle: (String, String, Double?, PaymentCycle, String) -> Unit,
    onUpdatePersonRole: (String, String, String, UnitPersonRole) -> Unit,
    onStartImport: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    var showNeedsReviewOnly by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<Pair<String, DraftTaskLeaseItem>?>(null) }
    var editingPropName by remember { mutableStateOf<DraftPropertyGroup?>(null) }

    val preview = state.preview

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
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
                        Text(
                            text = tr("ملخص التحليل والمعاينة قبل الاعتماد", "Pre-Import Analysis & Preview"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                text = if (isEn) "${preview.discoveredListsCount} Lists" else "القوائم: ${ltr(preview.discoveredListsCount.toString())}",
                                containerColor = colors.surfaceSubtle,
                                contentColor = colors.textPrimary
                            )
                            StatusPill(
                                text = if (isEn) "${preview.discoveredTasksCount} Tasks" else "المهام: ${ltr(preview.discoveredTasksCount.toString())}",
                                containerColor = colors.surfaceSubtle,
                                contentColor = colors.textPrimary
                            )
                            StatusPill(
                                text = if (isEn) "${preview.totalPeopleCount} People" else "الأشخاص: ${ltr(preview.totalPeopleCount.toString())}",
                                containerColor = colors.surfaceSubtle,
                                contentColor = colors.textPrimary
                            )
                            StatusPill(
                                text = if (isEn) {
                                    "${preview.suggestedPropertiesAndUnitsCount} Suggested (${preview.suggestedPropertiesCount} Properties / ${preview.totalUnitsCount} Units)"
                                } else {
                                    "المقترح: ${arCount(preview.suggestedPropertiesCount, "عقار", "عقاران", "عقارات")} / ${arCount(preview.totalUnitsCount, "وحدة", "وحدتان", "وحدات")}"
                                },
                                containerColor = colors.surfaceSubtle,
                                contentColor = colors.textPrimary
                            )
                            StatusPill(
                                text = if (isEn) "${preview.totalAttachmentsCount} Attachments" else "المرفقات: ${ltr(preview.totalAttachmentsCount.toString())}",
                                containerColor = colors.surfaceSubtle,
                                contentColor = colors.textPrimary
                            )
                            StatusPill(
                                text = if (isEn) "${preview.newRecordsCount} New" else "جديدة: ${ltr(preview.newRecordsCount.toString())}",
                                containerColor = colors.successBg,
                                contentColor = colors.successText,
                                borderColor = colors.successBorder
                            )
                            StatusPill(
                                text = if (isEn) "${preview.existingMatchedOrUpdatedCount} Matched / Updated" else "مطابقة / محدثة: ${ltr(preview.existingMatchedOrUpdatedCount.toString())}",
                                containerColor = colors.surfaceSubtle,
                                contentColor = colors.primaryAccent
                            )
                            if (preview.needsReviewCount > 0) {
                                StatusPill(
                                    text = if (isEn) "${preview.needsReviewCount} Needs Review" else "تحتاج مراجعة: ${ltr(preview.needsReviewCount.toString())}",
                                    containerColor = colors.amberBackground,
                                    contentColor = colors.amberText,
                                    borderColor = colors.amberBorder
                                )
                            }
                            if (preview.skippedDuplicatesCount > 0) {
                                StatusPill(
                                    text = if (isEn) "${preview.skippedDuplicatesCount} Duplicates Skipped" else "مكررات متخطاة: ${ltr(preview.skippedDuplicatesCount.toString())}",
                                    containerColor = colors.surfaceSubtle,
                                    contentColor = colors.textMuted
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !showNeedsReviewOnly,
                                onClick = { showNeedsReviewOnly = false },
                                label = {
                                    Text(
                                        if (isEn) "All (${preview.includedTasksCount})"
                                        else "الكل (${ltr(preview.includedTasksCount.toString())})"
                                    )
                                },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(!showNeedsReviewOnly)
                            )
                            FilterChip(
                                selected = showNeedsReviewOnly,
                                onClick = { showNeedsReviewOnly = true },
                                label = {
                                    Text(
                                        if (isEn) "Needs Review (${preview.needsReviewCount})"
                                        else "يحتاج مراجعة (${ltr(preview.needsReviewCount.toString())})"
                                    )
                                },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(showNeedsReviewOnly),
                                modifier = Modifier.testTag("ms_todo_needs_review_filter")
                            )
                        }
                    }
                }
            }

            if (preview.propertyGroups.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = tr("لا توجد قوائم تحتوي على مهام للاستيراد", "No lists with tasks found to import"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            items(preview.propertyGroups, key = { it.sourceListId }) { group ->
                val displayedItems = if (showNeedsReviewOnly) {
                    group.items.filter { it.needsReview || it.isLocalManuallyEditedConflict }
                } else {
                    group.items
                }
                if (displayedItems.isEmpty() && showNeedsReviewOnly) return@items

                var expanded by remember(group.sourceListId) { mutableStateOf(true) }
                var listClassMenuOpen by remember(group.sourceListId) { mutableStateOf(false) }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(
                        1.dp,
                        if (group.listClassification == MsListClassification.NEEDS_REVIEW) colors.amberBorder else colors.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = group.includeInImport,
                                onCheckedChange = { onTogglePropertyIncluded(group.sourceListId, it) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = group.propertyName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { editingPropName = group },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = tr("تعديل اسم القائمة", "Edit list name"),
                                            tint = colors.primaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = colors.surfaceSubtle,
                                            border = BorderStroke(1.dp, colors.border),
                                            modifier = Modifier.clickable { listClassMenuOpen = true }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Rounded.Category, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(13.dp))
                                                Text(
                                                    text = group.listClassification.localizedLabel(lang),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textPrimary
                                                )
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = listClassMenuOpen,
                                            onDismissRequest = { listClassMenuOpen = false }
                                        ) {
                                            MsListClassification.entries.forEach { cls ->
                                                DropdownMenuItem(
                                                    text = { Text(cls.localizedLabel(lang)) },
                                                    onClick = {
                                                        onSetListClassification(group.sourceListId, cls)
                                                        listClassMenuOpen = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (isEn) {
                                            if (group.items.size == 1) "1 item" else "${group.items.size} items"
                                        } else {
                                            arCount(group.items.size, "عنصر", "عنصران", "عناصر")
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            IconButton(onClick = { expanded = !expanded }) {
                                Icon(
                                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = tr("تبديل", "Toggle"),
                                    tint = colors.textMuted
                                )
                            }
                        }

                        if (group.similarListWarningAr.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.amberBackground,
                                border = BorderStroke(1.dp, colors.amberBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isEn) group.similarListWarningEn else group.similarListWarningAr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.amberText,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (group.matchedExistingPropertyId != null && group.listClassification.createsPropertyRecord) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.amberBackground,
                                border = BorderStroke(1.dp, colors.amberBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (isEn) {
                                            "Matches existing property: ${group.matchedExistingPropertyName}"
                                        } else {
                                            "يتطابق مع عقار حالي: ${group.matchedExistingPropertyName}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.amberText
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ConflictResolutionChoice.entries.forEach { choice ->
                                            val sel = group.conflictChoice == choice
                                            FilterChip(
                                                selected = sel,
                                                onClick = { onSetPropertyConflictChoice(group.sourceListId, choice) },
                                                label = { Text(choice.localizedLabel(lang), style = MaterialTheme.typography.labelSmall) },
                                                colors = emeraldFilterChipColors(),
                                                border = emeraldFilterChipBorder(sel)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (expanded && group.includeInImport) {
                            displayedItems.forEach { taskItem ->
                                PreviewTaskRow(
                                    taskItem = taskItem,
                                    lang = lang,
                                    onToggleInclude = { onToggleTaskIncluded(group.sourceListId, taskItem.sourceTaskId, it) },
                                    onChangeRecordKind = { newKind ->
                                        onUpdateTaskRecordKind(group.sourceListId, taskItem.sourceTaskId, newKind)
                                    },
                                    onChangeSyncAction = { newAction ->
                                        onUpdateTaskSyncAction(group.sourceListId, taskItem.sourceTaskId, newAction)
                                    },
                                    onEditClick = { editingTask = group.sourceListId to taskItem },
                                    onChangePersonRole = { personId, newRole ->
                                        onUpdatePersonRole(group.sourceListId, taskItem.sourceTaskId, personId, newRole)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (preview.tasksCountAudit.totalTasks > 0) {
                item(key = "phase3_tasks_audit") {
                    ActiveTasksAuditPreviewCard(audit = preview.tasksCountAudit, isEn = isEn)
                }
            }

            if (preview.contextualUnitSummaries.isNotEmpty()) {
                item(key = "phase3_unit_contextual_summaries") {
                    ContextualUnitSummariesCard(
                        summaries = preview.contextualUnitSummaries,
                        lang = lang
                    )
                }
            }

            if (preview.reviewQueue.isNotEmpty()) {
                item(key = "phase3_review_queue") {
                    ReviewQueuePreviewCard(
                        items = preview.reviewQueue,
                        isEn = isEn
                    )
                }
            }
        }

        Surface(
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = onStartImport,
                    enabled = preview.includedTasksCount > 0 && !state.isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("ms_todo_start_import_button")
                ) {
                    Text(
                        text = tr("اعتماد وبدء الاستيراد إلى عقار بلس", "Confirm & Import to Aqar Plus"),
                        color = colors.onPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    editingPropName?.let { group ->
        var draftName by remember(group.sourceListId) { mutableStateOf(group.propertyName) }
        AlertDialog(
            onDismissRequest = { editingPropName = null },
            containerColor = colors.surface,
            title = { Text(tr("تعديل الاسم", "Edit Name"), color = colors.textPrimary) },
            text = {
                EmeraldTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = tr("الاسم", "Name"),
                    imeAction = ImeAction.Done
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (draftName.isNotBlank()) onRenameProperty(group.sourceListId, draftName.trim())
                    editingPropName = null
                }) { Text(tr("حفظ", "Save"), color = colors.primaryAccent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { editingPropName = null }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
        )
    }

    editingTask?.let { (listId, taskItem) ->
        var unitsText by remember(taskItem.sourceTaskId) { mutableStateOf(taskItem.unitNumbers.joinToString(", ")) }
        var rentText by remember(taskItem.sourceTaskId) { mutableStateOf(taskItem.rentAmount?.toString().orEmpty()) }
        var cycle by remember(taskItem.sourceTaskId) { mutableStateOf(taskItem.paymentCycle) }
        AlertDialog(
            onDismissRequest = { editingTask = null },
            containerColor = colors.surface,
            title = { Text(tr("تعديل وتأكيد البيانات قبل الاستيراد", "Edit & Confirm Before Import"), color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmeraldTextField(
                        value = unitsText,
                        onValueChange = { unitsText = it },
                        label = tr("الوحدات (افصل بفاصلة)", "Units (comma separated)"),
                        imeAction = ImeAction.Next
                    )
                    EmeraldTextField(
                        value = rentText,
                        onValueChange = { rentText = it },
                        label = tr("قيمة الإيجار المؤكدة", "Confirmed Rent Amount"),
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    )
                    Text(tr("دورة السداد", "Payment Cycle"), style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            PaymentCycle.MONTHLY,
                            PaymentCycle.QUARTERLY,
                            PaymentCycle.SEMI_ANNUALLY,
                            PaymentCycle.ANNUALLY
                        ).forEach { c ->
                            FilterChip(
                                selected = cycle == c,
                                onClick = { cycle = c },
                                label = { Text(c.localizedLabel(lang), style = MaterialTheme.typography.labelSmall) },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(cycle == c)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsedRent = Formatters.toLatinDigits(rentText).toDoubleOrNull()
                    onUpdateTaskRentAndCycle(listId, taskItem.sourceTaskId, parsedRent, cycle, unitsText)
                    editingTask = null
                }) { Text(tr("تحديث", "Update"), color = colors.primaryAccent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { editingTask = null }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveTasksAuditPreviewCard(
    audit: ActiveTasksCountAudit,
    isEn: Boolean
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ms_todo_tasks_audit_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Text(
                    text = tr("تدقيق عدد وحالة المهام قبل الحفظ", "Tasks Count & Temporal State Audit"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    text = if (isEn) "Total: ${audit.totalTasks}" else "الإجمالي: ${ltr(audit.totalTasks.toString())}",
                    containerColor = colors.surfaceSubtle,
                    contentColor = colors.textPrimary
                )
                StatusPill(
                    text = if (isEn) "Completed: ${audit.completedTasks}" else "مكتملة: ${ltr(audit.completedTasks.toString())}",
                    containerColor = colors.surfaceSubtle,
                    contentColor = colors.textPrimary
                )
                StatusPill(
                    text = if (isEn) "Open/Incomplete: ${audit.incompleteTasks}" else "غير مكتملة: ${ltr(audit.incompleteTasks.toString())}",
                    containerColor = colors.surfaceSubtle,
                    contentColor = colors.textPrimary
                )
                StatusPill(
                    text = if (isEn) "Completed Scheduled: ${audit.completedWithDueDateCount}" else "مهمة مكتملة بموعد: ${ltr(audit.completedWithDueDateCount.toString())}",
                    containerColor = colors.surfaceSubtle,
                    contentColor = colors.primaryAccent
                )
                if (audit.overdueUnpaidCount > 0) {
                    StatusPill(
                        text = if (isEn) "Overdue / Unpaid: ${audit.overdueUnpaidCount}" else "متأخرة / غير مسددة: ${ltr(audit.overdueUnpaidCount.toString())}",
                        containerColor = colors.amberBackground,
                        contentColor = colors.amberText,
                        borderColor = colors.amberBorder
                    )
                }
                if (audit.upcomingCount > 0) {
                    StatusPill(
                        text = if (isEn) "Upcoming: ${audit.upcomingCount}" else "قادمة: ${ltr(audit.upcomingCount.toString())}",
                        containerColor = colors.successBg,
                        contentColor = colors.successText,
                        borderColor = colors.successBorder
                    )
                }
                if (audit.completedGeneralCount > 0) {
                    StatusPill(
                        text = if (isEn) "Completed General: ${audit.completedGeneralCount}" else "مكتملة عامة: ${ltr(audit.completedGeneralCount.toString())}",
                        containerColor = colors.surfaceSubtle,
                        contentColor = colors.textMuted
                    )
                }
                if (audit.openNotesOrFollowUpsCount > 0) {
                    StatusPill(
                        text = if (isEn) "Open Notes: ${audit.openNotesOrFollowUpsCount}" else "ملاحظات مفتوحة: ${ltr(audit.openNotesOrFollowUpsCount.toString())}",
                        containerColor = colors.surfaceSubtle,
                        contentColor = colors.textMuted
                    )
                }
                if (audit.cancelledCount > 0 || audit.duplicateCount > 0) {
                    StatusPill(
                        text = if (isEn) "Excluded (Cancelled/Dup): ${audit.cancelledCount + audit.duplicateCount}" else "مستبعد (ملغاة/مكررة): ${ltr((audit.cancelledCount + audit.duplicateCount).toString())}",
                        containerColor = colors.surfaceSubtle,
                        contentColor = colors.textMuted
                    )
                }
            }
            if (audit.completedScheduledNonPaymentCount > 0) {
                Text(
                    text = if (isEn) {
                        "${audit.completedScheduledNonPaymentCount} completed tasks with due dates have no payment proof and were NOT marked as paid rent."
                    } else {
                        "${ltr(audit.completedScheduledNonPaymentCount.toString())} مهمة مكتملة بموعد استحقاق لا تحمل دليل دفع، ولم تُحوّل تلقائياً إلى دفعة مدفوعة."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContextualUnitSummariesCard(
    summaries: List<UnitContextualSummary>,
    lang: String
) {
    val colors = AppColors.current
    val isEn = lang == "en"
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ms_todo_contextual_unit_summary")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = tr("ملخص السياق الموحد للوحدات", "Unified Unit Contextual Summary"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            summaries.forEach { summary ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${summary.propertyName} • ${summary.unitLabel}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (summary.isInheritedFromListName) {
                                StatusPill(
                                    text = tr("موروثة من القائمة", "From list name"),
                                    containerColor = colors.surfaceSubtle,
                                    contentColor = colors.primaryAccent
                                )
                            }
                        }
                        if (summary.currentTenants.isNotEmpty()) {
                            Text(
                                text = (if (isEn) "Current tenant: " else "المستأجر الحالي: ") +
                                    summary.currentTenants.joinToString("، ") { it.person.fullName },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                        if (summary.formerTenants.isNotEmpty()) {
                            Text(
                                text = (if (isEn) "Former tenant: " else "المستأجر السابق: ") +
                                    summary.formerTenants.joinToString("، ") { it.person.fullName },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        if (summary.associatedRoles.isNotEmpty()) {
                            Text(
                                text = (if (isEn) "Associated roles: " else "أدوار مرتبطة: ") +
                                    summary.associatedRoles.joinToString("، ") {
                                        "${it.person.fullName} (${it.person.role.localizedLabel(lang)})"
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        if (summary.confirmedRentAmount != null && summary.confirmedRentAmount > 0.0) {
                            Text(
                                text = (if (isEn) "Rent: " else "الإيجار: ") +
                                    "${ltr(Formatters.formatNumber(summary.confirmedRentAmount))} ${summary.currencyCode} (${summary.paymentCycle.localizedLabel(lang)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primaryAccent
                            )
                        }
                        if (summary.utilities.isNotEmpty()) {
                            Text(
                                text = summary.utilities.joinToString(" • ") {
                                    "${it.fieldType.localizedLabel(lang)}: ${ltr(it.value)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary
                            )
                        }
                        if (summary.obligations.isNotEmpty()) {
                            Text(
                                text = summary.obligations.joinToString(" • ") { ob ->
                                    val amtTxt = ob.amount?.let { " ${ltr(Formatters.formatNumber(it))} ${ob.currencyCode}" } ?: ""
                                    val paidTag = if (ob.isPaid) {
                                        if (isEn) " (Paid)" else " (مسدد)"
                                    } else {
                                        if (isEn) " (Unpaid/Unconfirmed)" else " (بدون دليل دفع)"
                                    }
                                    "${ob.kind.localizedLabel(lang)}$amtTxt$paidTag"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        if (summary.recurrenceCycles.isNotEmpty()) {
                            summary.recurrenceCycles.forEach { rec ->
                                Text(
                                    text = if (isEn) rec.summaryEn else rec.summaryAr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                        if (summary.attachmentSources.isNotEmpty()) {
                            Text(
                                text = (if (isEn) "Attachments: " else "المرفقات: ") +
                                    summary.attachmentSources.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewQueuePreviewCard(
    items: List<ReviewDataItem>,
    isEn: Boolean
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.amberBackground,
        border = BorderStroke(1.dp, colors.amberBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ms_todo_review_queue_section")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.amberText, modifier = Modifier.size(18.dp))
                Text(
                    text = tr("بيانات تحتاج مراجعة (${ltr(items.size.toString())})", "Data Needing Review (${items.size})"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.amberText
                )
            }
            items.forEach { item ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val scopeLabel = listOf(item.propertyName, item.unitLabel).filter { it.isNotBlank() }.joinToString(" • ")
                    if (scopeLabel.isNotBlank()) {
                        Text(
                            text = scopeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = if (isEn) item.reasonEn else item.reasonAr,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.amberText
                    )
                    if (item.sourceLabel.isNotBlank()) {
                        Text(
                            text = if (isEn) "Source: ${item.sourceLabel}" else "المصدر: ${item.sourceLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    HorizontalDivider(color = colors.amberBorder.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewTaskRow(
    taskItem: DraftTaskLeaseItem,
    lang: String,
    onToggleInclude: (Boolean) -> Unit,
    onChangeRecordKind: (MsTaskRecordKind) -> Unit,
    onChangeSyncAction: (SyncItemAction) -> Unit,
    onEditClick: () -> Unit,
    onChangePersonRole: (String, UnitPersonRole) -> Unit
) {
    val colors = AppColors.current
    val isEn = lang == "en"
    var kindMenuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.canvasBg,
        border = BorderStroke(
            1.dp,
            when {
                taskItem.isLocalManuallyEditedConflict -> colors.error.copy(alpha = 0.45f)
                taskItem.needsReview -> colors.amberBorder
                else -> colors.border
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = taskItem.includeInImport, onCheckedChange = onToggleInclude)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = taskItem.rawTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.surfaceSubtle,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.clickable { kindMenuOpen = true }
                            ) {
                                Text(
                                    text = taskItem.recordKind.localizedLabel(lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primaryAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = kindMenuOpen,
                                onDismissRequest = { kindMenuOpen = false }
                            ) {
                                MsTaskRecordKind.entries.forEach { k ->
                                    DropdownMenuItem(
                                        text = { Text(k.localizedLabel(lang)) },
                                        onClick = {
                                            onChangeRecordKind(k)
                                            kindMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                        Text(
                            text = buildTaskSummarySubtitle(taskItem, lang),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onEditClick) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = tr("تعديل", "Edit"),
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (taskItem.dueDayOfMonth != null || taskItem.reminderHour != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(15.dp))
                    Text(
                        text = buildString {
                            taskItem.dueDayOfMonth?.let { day ->
                                append(if (isEn) "Due day $day" else "الاستحقاق يوم ${ltr(day.toString())}")
                                taskItem.dueMonthOfYear?.let { m -> append("/${ltr(m.toString())}") }
                            }
                            if (taskItem.reminderHour != null) {
                                val min = (taskItem.reminderMinute ?: 0).toString().padStart(2, '0')
                                if (isNotEmpty()) append(" • ")
                                append(if (isEn) "Reminder ${taskItem.reminderHour}:$min" else "تذكير ${ltr("${taskItem.reminderHour}:$min")}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }

            if (taskItem.people.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    taskItem.people.forEach { person ->
                        var roleMenuOpen by remember { mutableStateOf(false) }
                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.clickable { roleMenuOpen = true }
                            ) {
                                Text(
                                    text = "${person.fullName} (${person.role.localizedLabel(lang)})${
                                        if (person.primaryPhone.isNotBlank()) " • ${ltr(person.primaryPhone)}" else ""
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = roleMenuOpen,
                                onDismissRequest = { roleMenuOpen = false }
                            ) {
                                UnitPersonRole.entries.forEach { role ->
                                    DropdownMenuItem(
                                        text = { Text(role.localizedLabel(lang)) },
                                        onClick = {
                                            onChangePersonRole(person.tempId, role)
                                            roleMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (taskItem.attachments.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(15.dp))
                    Text(
                        text = taskItem.attachments.joinToString(", ") { ltr(it.fileName) },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (taskItem.isLocalManuallyEditedConflict) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.errorContainer,
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isEn) taskItem.conflictReasonEn else taskItem.conflictReasonAr,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.error
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(SyncItemAction.KEEP_LOCAL_SKIP_UPDATE, SyncItemAction.UPDATE_FROM_MICROSOFT).forEach { act ->
                                val selected = taskItem.syncAction == act
                                FilterChip(
                                    selected = selected,
                                    onClick = { onChangeSyncAction(act) },
                                    label = { Text(act.localizedLabel(lang), style = MaterialTheme.typography.labelSmall) },
                                    colors = emeraldFilterChipColors(),
                                    border = emeraldFilterChipBorder(selected)
                                )
                            }
                        }
                    }
                }
            } else if (taskItem.isUnchangedFromPreviousSync) {
                StatusPill(
                    text = tr("مطابق تماماً للاستيراد السابق (سيتم التخطي)", "Identical to previous import (will skip)"),
                    containerColor = colors.surfaceSubtle,
                    contentColor = colors.textMuted
                )
            }

            if (taskItem.needsReview) {
                val reasons = if (isEn) taskItem.reviewReasonsEn else taskItem.reviewReasonsAr
                if (reasons.isNotEmpty()) {
                    Text(
                        text = (if (isEn) "Needs review: " else "يحتاج مراجعة قبل الحفظ: ") + reasons.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.amberText
                    )
                }
            }
        }
    }
}

private fun buildTaskSummarySubtitle(item: DraftTaskLeaseItem, lang: String): String {
    val isEn = lang == "en"
    return when (item.recordKind) {
        MsTaskRecordKind.UNIT_RENT_RECORD -> buildString {
            if (item.unitNumbers.isNotEmpty()) {
                append(item.unitNumbers.joinToString(" + "))
            } else {
                append(if (isEn) "No unit number" else "بدون رقم وحدة")
            }
            append(" • ")
            if (item.rentAmount != null && item.rentAmount > 0) {
                append(ltr("${Formatters.formatNumber(item.rentAmount)} ${item.currencyCode}"))
            } else {
                append(if (isEn) "Rent unconfirmed" else "إيجار غير مؤكد")
            }
            append(" • ")
            append(item.paymentCycle.localizedLabel(lang))
        }
        MsTaskRecordKind.MAINTENANCE_EXPENSE -> {
            if (item.expenseAmount != null && item.expenseAmount > 0) {
                if (isEn) "Confirmed expense: ${Formatters.formatNumber(item.expenseAmount)}"
                else "مصروف مؤكد: ${ltr("${Formatters.formatNumber(item.expenseAmount)} ${item.currencyCode}")}"
            } else {
                if (isEn) "Maintenance task (no invoice total)" else "متابعة صيانة (دون فاتورة مالية)"
            }
        }
        MsTaskRecordKind.PERSON_CONTACT -> if (isEn) "Contact / owner link only" else "سجل شخص / تواصل (دون إنشاء عقد وهمي)"
        MsTaskRecordKind.TASK_REMINDER -> if (isEn) "Calendar reminder task" else "مهمة وتذكير بالمتابعة"
        MsTaskRecordKind.ATTACHMENT_ONLY -> if (isEn) "Files only" else "نقل مرفقات فقط"
        MsTaskRecordKind.NOTE_OR_INFO -> if (isEn) "General note" else "ملاحظة عامة"
        MsTaskRecordKind.NEEDS_REVIEW -> if (isEn) "Excluded until classified" else "مستبعد تلقائياً حتى المراجعة"
    }
}

@Composable
internal fun ImportingStageContent(state: MsToDoUiState) {
    val colors = AppColors.current
    val prog = state.progress
    val fraction = if (prog.totalItems > 0) {
        (prog.processedItems.toFloat() / prog.totalItems.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(color = colors.primaryAccent, strokeWidth = 3.dp)
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = tr("جاري التحقق من البيانات وحفظها محلياً...", "Validating & Saving Data Locally..."),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { fraction },
            color = colors.primaryAccent,
            trackColor = colors.progressTrack,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "${ltr("${prog.processedItems} / ${prog.totalItems}")} • ${prog.currentLabel}",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportStageContent(
    state: MsToDoUiState,
    onNewImport: () -> Unit,
    onClose: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val report = state.report ?: return

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.successBg,
                border = BorderStroke(1.dp, colors.successBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ms_todo_report_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = colors.successText)
                        Text(
                            text = tr("اكتمل الاستيراد إلى عقار بلس", "Import Completed to Aqar Plus"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.successText
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(if (isEn) "${report.importedProperties} Properties" else arCount(report.importedProperties, "عقار", "عقاران", "عقارات"), colors.surface, colors.textPrimary)
                        StatusPill(if (isEn) "${report.importedUnits} Units" else arCount(report.importedUnits, "وحدة", "وحدتان", "وحدات"), colors.surface, colors.textPrimary)
                        StatusPill(if (isEn) "${report.importedTenants} People" else arCount(report.importedTenants, "شخص", "شخصان", "أشخاص"), colors.surface, colors.textPrimary)
                        StatusPill(if (isEn) "${report.importedLeaseGroups} Leases" else arCount(report.importedLeaseGroups, "مجموعة إيجار", "مجموعتا إيجار", "مجموعات إيجار"), colors.surface, colors.textPrimary)
                        StatusPill(if (isEn) "${report.importedPayments} Payments" else arCount(report.importedPayments, "دفعة", "دفعتان", "دفعات"), colors.surface, colors.textPrimary)
                        if (report.importedExpenses > 0) {
                            StatusPill(if (isEn) "${report.importedExpenses} Expenses" else arCount(report.importedExpenses, "مصروف", "مصروفان", "مصروفات"), colors.surface, colors.textPrimary)
                        }
                        if (report.importedTasks > 0) {
                            StatusPill(if (isEn) "${report.importedTasks} Tasks" else arCount(report.importedTasks, "مهمة", "مهمتان", "مهام"), colors.surface, colors.textPrimary)
                        }
                        StatusPill(if (isEn) "${report.importedAttachments} Attachments" else arCount(report.importedAttachments, "مرفق", "مرفقان", "مرفقات"), colors.surface, colors.textPrimary)
                        if (report.updatedRecords > 0) {
                            StatusPill(if (isEn) "${report.updatedRecords} Updated" else "${ltr(report.updatedRecords.toString())} محدثة", colors.surface, colors.primaryAccent)
                        }
                        if (report.skippedDuplicates > 0) {
                            StatusPill(if (isEn) "${report.skippedDuplicates} Skipped" else "${ltr(report.skippedDuplicates.toString())} متخطاة", colors.surface, colors.textMuted)
                        }
                        if (report.needsReviewCount > 0) {
                            StatusPill(if (isEn) "${report.needsReviewCount} Needs Review" else "${ltr(report.needsReviewCount.toString())} قيد المراجعة", colors.amberBackground, colors.amberText)
                        }
                    }
                }
            }
        }

        if (report.failedFiles.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.errorContainer,
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isEn) "Failed Attachments (${report.failedFiles.size})" else "ملفات تعذر نقلها (${ltr(report.failedFiles.size.toString())})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.error
                        )
                        report.failedFiles.forEach { fail ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${ltr(fail.fileName)} (${fail.taskTitle})", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                                Text(fail.reason, style = MaterialTheme.typography.labelSmall, color = colors.error)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onNewImport,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text(tr("استيراد آخر", "New Import"), color = colors.textPrimary)
                }
                Button(
                    onClick = onClose,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ms_todo_report_done_button")
                ) {
                    Text(tr("تم", "Done"), color = colors.onPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun ExistingAuditDialog(
    audit: ExistingDuplicateAuditReport,
    isScanning: Boolean,
    auditMessage: String?,
    onRefreshScan: () -> Unit,
    onApproveMerge: (DuplicateCandidateGroup, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.primaryAccent)
                Text(
                    tr("فحص السجلات الحالية والتكرارات", "Database Audit & Duplicates"),
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.canvasBg,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tr("تمييز البيانات الأصلية عن المستوردة:", "Original vs. Imported Records:"),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isEn) {
                                    "Original: ${audit.originalPropertiesCount} Properties / ${audit.originalUnitsCount} Units / ${audit.originalTenantsCount} People\nImported: ${audit.importedPropertiesCount} Properties / ${audit.importedUnitsCount} Units / ${audit.importedTenantsCount} People"
                                } else {
                                    "أصلية: ${arCount(audit.originalPropertiesCount, "عقار", "عقاران", "عقارات")} / ${arCount(audit.originalUnitsCount, "وحدة", "وحدتان", "وحدات")} / ${arCount(audit.originalTenantsCount, "شخص", "شخصان", "أشخاص")}\nمستوردة: ${arCount(audit.importedPropertiesCount, "عقار", "عقاران", "عقارات")} / ${arCount(audit.importedUnitsCount, "وحدة", "وحدتان", "وحدات")} / ${arCount(audit.importedTenantsCount, "شخص", "شخصان", "أشخاص")}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                            if (audit.suspectAutoCreatedUnitsCount > 0 || audit.suspectPaidPaymentsCount > 0) {
                                Text(
                                    text = if (isEn) {
                                        "Suspect legacy records flagged: ${audit.suspectAutoCreatedUnitsCount} units, ${audit.suspectPaidPaymentsCount} payments."
                                    } else {
                                        "سجلات قديمة تحتاج انتباهاً: ${ltr(audit.suspectAutoCreatedUnitsCount.toString())} وحدات، ${ltr(audit.suspectPaidPaymentsCount.toString())} دفعات."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.amberText
                                )
                            }
                        }
                    }
                }

                if (!auditMessage.isNullOrBlank()) {
                    item {
                        Text(auditMessage, style = MaterialTheme.typography.labelMedium, color = colors.successText)
                    }
                }

                if (audit.duplicateGroups.isEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText)
                            Text(
                                tr("لا توجد سجلات مكررة حالياً في قاعدة البيانات.", "No duplicate records detected in database."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                } else {
                    items(audit.duplicateGroups, key = { it.groupKey }) { group ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.amberBackground,
                            border = BorderStroke(1.dp, colors.amberBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "${group.entityType.localizedLabel(lang)}: ${if (isEn) group.reasonEn else group.reasonAr}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.amberText
                                )
                                group.records.forEach { rec ->
                                    val originTag = if (rec.isImported) tr("مستورد", "Imported") else tr("أصلي", "Original")
                                    val keepTag = if (rec.entityId == group.recommendedKeepId) tr(" (مقترح للإبقاء)", " (Keep)") else ""
                                    Text(
                                        text = "${rec.primaryLabel} [$originTag]$keepTag",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary
                                    )
                                }
                                Button(
                                    onClick = { onApproveMerge(group, group.recommendedKeepId) },
                                    enabled = !isScanning,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ms_todo_approve_merge_${group.groupKey}")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.MergeType, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        tr("اعتماد الدمج اليدوي وتنظيف التكرار", "Approve Merge & Remove Duplicate"),
                                        color = colors.onPrimary,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onRefreshScan, enabled = !isScanning) {
                Text(tr("إعادة الفحص", "Re-scan"), color = colors.primaryAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إغلاق", "Close"), color = colors.textMuted)
            }
        }
    )
}

@Composable
internal fun DeveloperDiagnosticsDialog(
    diagnostics: List<MsToDoDiagnosticEntry>,
    customClientIdInput: String = "",
    isClientConfigured: Boolean = false,
    isUsingEnvironmentClientId: Boolean = false,
    onUpdateClientId: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    var draftClientId by remember(customClientIdInput) { mutableStateOf(customClientIdInput) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                tr("سجل التشخيص التقني (للمطور)", "Developer Diagnostic Log"),
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                customClientIdInput.isNotBlank() -> tr(
                                    "معرّف تطبيق المطور (Custom Client ID) مفعّل يدوياً",
                                    "Custom Client ID override active"
                                )
                                isUsingEnvironmentClientId -> tr(
                                    "معرّف التطبيق مضبوط من إعدادات البناء (BuildConfig)",
                                    "Client ID configured from build environment"
                                )
                                isClientConfigured -> tr(
                                    "معرّف التطبيق مضبوط وجاهز للاتصال",
                                    "Client ID configured"
                                )
                                else -> tr(
                                    "معرّف التطبيق غير مضبوط — يمكن إدخال Client ID للمطور هنا",
                                    "Client ID not configured — enter developer Client ID below"
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isClientConfigured) colors.primaryAccent else colors.textMuted
                        )
                        EmeraldTextField(
                            value = draftClientId,
                            onValueChange = { draftClientId = it },
                            label = tr("معرّف العميل (Client ID)", "Client ID"),
                            placeholder = "00000000-0000-0000-0000-000000000000",
                            imeAction = ImeAction.Done,
                            testTag = "ms_todo_dev_client_id_input"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    draftClientId = ""
                                    onUpdateClientId("")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ms_todo_dev_client_id_clear_button")
                            ) {
                                Text(tr("مسح", "Clear"))
                            }
                            Button(
                                onClick = { onUpdateClientId(draftClientId.trim()) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ms_todo_dev_client_id_save_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent)
                            ) {
                                Text(tr("حفظ", "Save"))
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (diagnostics.isEmpty()) {
                        item {
                            Text(tr("لا توجد أحداث مسجلة بعد.", "No events logged yet."), color = colors.textMuted)
                        }
                    } else {
                        items(diagnostics) { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = ltr("[${entry.level}] ${entry.code}"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.level == "ERROR") colors.error else colors.primaryAccent
                                )
                                Text(
                                    text = if (isEn) entry.summaryEn else entry.summaryAr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                                HorizontalDivider(color = colors.border)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إغلاق", "Close"), color = colors.primaryAccent)
            }
        }
    )
}
