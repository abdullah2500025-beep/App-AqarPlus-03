package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.FormDraftEntity
import com.example.forms.DraftManager
import com.example.forms.FormSessionStatus
import com.example.forms.FormType
import com.example.localization.lLang
import com.example.localization.tr
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters

@Composable
fun DraftsScreen(
    drafts: List<FormDraftEntity>,
    onResumeDraft: (FormDraftEntity) -> Unit,
    onDeleteDraft: (FormDraftEntity) -> Unit,
    isRouteActive: Boolean = true
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val listState = rememberLazyListState()
    var selectedTypeFilter by remember { mutableStateOf<String?>(null) }
    var pendingDeleteDraft by remember { mutableStateOf<FormDraftEntity?>(null) }

    ResetOnRouteLeaveEffect(
        isRouteActive = LocalRouteActive.current && isRouteActive,
        listState = listState
    ) {
        selectedTypeFilter = null
        pendingDeleteDraft = null
    }

    val availableFormTypes = remember(drafts) {
        drafts.map { it.formType }.distinct()
    }

    val filteredDrafts = remember(drafts, selectedTypeFilter) {
        if (selectedTypeFilter == null) drafts else drafts.filter { it.formType == selectedTypeFilter }
    }

    val bottomClearance = LocalBottomBarClearance.current

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = 24.dp + bottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drafts_summary_card")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.primary.copy(alpha = 0.12f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = lLang(
                                lang,
                                "${drafts.size} مسودة نشطة قيد الاستكمال",
                                "${drafts.size} active draft(s) ready to resume"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = tr(
                                "المسودات محفوظة محلياً ولا تؤثر على الإيرادات أو المصروفات أو التقارير المالية قبل اعتمادها نهائياً.",
                                "Drafts are saved locally and excluded from revenues, expenses, and financial reports until approved."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }

        if (availableFormTypes.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTypeFilter == null,
                        onClick = { selectedTypeFilter = null },
                        label = { Text(tr("الكل (${drafts.size})", "All (${drafts.size})")) },
                        colors = emeraldFilterChipColors(),
                        border = emeraldFilterChipBorder(selectedTypeFilter == null),
                        modifier = Modifier.testTag("drafts_filter_all")
                    )
                    availableFormTypes.forEach { typeKey ->
                        val formType = FormType.entries.find { it.name == typeKey } ?: FormType.GENERIC
                        val count = drafts.count { it.formType == typeKey }
                        val selected = selectedTypeFilter == typeKey
                        FilterChip(
                            selected = selected,
                            onClick = { selectedTypeFilter = typeKey },
                            label = {
                                Text(
                                    lLang(
                                        lang,
                                        "${formType.titleAr} ($count)",
                                        "${formType.titleEn} ($count)"
                                    )
                                )
                            },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(selected),
                            modifier = Modifier.testTag("drafts_filter_$typeKey")
                        )
                    }
                }
            }
        }

        if (filteredDrafts.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().testTag("drafts_empty_state")) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Description,
                        title = tr("لا توجد مسودات غير مكتملة", "No Saved Drafts"),
                        subtitle = tr(
                            "عند بدء إدخال عقار أو مصروف والخروج قبل الحفظ النهائي، سيتم حفظ المسودة هنا تلقائياً لتتمكن من استكمالها لاحقاً.",
                            "When you start entering a property or expense and exit before final submission, your draft is automatically saved here to resume later."
                        )
                    )
                }
            }
        } else {
            items(filteredDrafts, key = { it.id }) { draft ->
                DraftItemCard(
                    draft = draft,
                    lang = lang,
                    onResume = { onResumeDraft(draft) },
                    onDeleteRequest = { pendingDeleteDraft = draft }
                )
            }
        }
    }

    pendingDeleteDraft?.let { target ->
        val formType = FormType.entries.find { it.name == target.formType } ?: FormType.GENERIC
        val title = target.displayTitle.ifBlank {
            if (lang == "en") formType.titleEn else formType.titleAr
        }
        AlertDialog(
            onDismissRequest = { pendingDeleteDraft = null },
            title = {
                Text(tr("حذف المسودة؟", "Delete Draft?"))
            },
            text = {
                Text(
                    lLang(
                        lang,
                        "سيتم حذف المسودة \"$title\" ومحتوياتها نهائياً ولن يمكن استعادتها.",
                        "Draft \"$title\" will be permanently deleted and cannot be recovered."
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteDraft = null
                        onDeleteDraft(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error),
                    modifier = Modifier.testTag("confirm_delete_draft_button")
                ) {
                    Text(tr("حذف نهائي", "Delete"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteDraft = null },
                    modifier = Modifier.testTag("cancel_delete_draft_button")
                ) {
                    Text(tr("إلغاء", "Cancel"))
                }
            }
        )
    }
}

@Composable
private fun DraftItemCard(
    draft: FormDraftEntity,
    lang: String,
    onResume: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val colors = AppColors.current
    val formType = FormType.entries.find { it.name == draft.formType } ?: FormType.GENERIC
    val statusEnum = FormSessionStatus.entries.find { it.name == draft.status } ?: FormSessionStatus.IN_PROGRESS
    val attachmentsCount = remember(draft.attachmentsJson) { DraftManager.countAttachments(draft) }
    val formIcon = when (formType) {
        FormType.PROPERTY -> Icons.Rounded.Apartment
        FormType.EXPENSE -> Icons.Rounded.ReceiptLong
        else -> Icons.Rounded.EditNote
    }
    val formTint = when (formType) {
        FormType.PROPERTY -> colors.primaryAccent
        FormType.EXPENSE -> colors.tertiary
        else -> colors.secondaryAccent
    }
    val titleText = draft.displayTitle.ifBlank {
        if (lang == "en") "${formType.titleEn} Draft" else "مسودة ${formType.titleAr}"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("draft_card_${draft.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = formTint.copy(alpha = 0.14f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = formIcon,
                        contentDescription = null,
                        tint = formTint,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (draft.summarySubtitle.isNotBlank()) {
                        Text(
                            text = draft.summarySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusPill(
                    text = if (lang == "en") formType.titleEn else formType.titleAr,
                    containerColor = formTint.copy(alpha = 0.12f),
                    contentColor = formTint
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = statusEnum.localizedLabel(lang),
                    containerColor = colors.primary.copy(alpha = 0.12f),
                    contentColor = colors.primaryAccent
                )
                if (draft.targetRecordId != null) {
                    StatusPill(
                        text = tr("تعديل سجل حالي", "Edit Mode"),
                        containerColor = colors.tertiary.copy(alpha = 0.14f),
                        contentColor = colors.tertiary
                    )
                }
                if (attachmentsCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = lLang(lang, "$attachmentsCount مرفق", "$attachmentsCount file(s)"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = Formatters.formatDate(draft.updatedAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDeleteRequest,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_draft_${draft.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("حذف", "Delete"))
                }

                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("resume_draft_${draft.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("استكمال النموذج", "Resume Form"),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
