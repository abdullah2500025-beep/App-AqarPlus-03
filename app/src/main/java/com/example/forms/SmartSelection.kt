package com.example.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.localization.tr
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
import com.example.utils.Formatters

data class SmartSelectableItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val isSelectable: Boolean = true,
    val disabledReason: String = "",
    val isWarning: Boolean = false
)

object SmartSelectionHelper {

    fun normalizeQuery(text: String): String {
        return Formatters.toLatinDigits(text.trim())
            .lowercase()
            .replace("أ", "ا")
            .replace("إ", "ا")
            .replace("آ", "ا")
            .replace("ة", "ه")
            .replace("ى", "ي")
    }

    fun filterItems(items: List<SmartSelectableItem>, query: String): List<SmartSelectableItem> {
        val norm = normalizeQuery(query)
        if (norm.isEmpty()) return items
        return items.filter { item ->
            normalizeQuery(item.title).contains(norm) ||
                normalizeQuery(item.subtitle).contains(norm) ||
                normalizeQuery(item.badge).contains(norm)
        }
    }
}

@Composable
fun SmartSelectionField(
    label: String,
    selectedItem: SmartSelectableItem?,
    items: List<SmartSelectableItem>,
    onSelect: (SmartSelectableItem) -> Unit,
    placeholder: String = tr("اختر...", "Select..."),
    required: Boolean = false,
    leadingIcon: ImageVector? = null,
    searchable: Boolean = true,
    allowQuickAdd: Boolean = false,
    quickAddLabel: String = tr("إضافة جديدة", "Quick Add"),
    onQuickAdd: (() -> Unit)? = null,
    isError: Boolean = false,
    errorText: String? = null,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = AppColors.current
    var showSelectorDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isError) colors.error else colors.textPrimary
                )
                if (required) {
                    Text(
                        text = " *",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primaryAccent
                    )
                }
            }
            val selectedBadge = selectedItem?.badge
            if (!selectedBadge.isNullOrBlank()) {
                StatusPill(
                    text = selectedBadge,
                    containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                    contentColor = colors.primaryAccent
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.fieldContainer,
            border = BorderStroke(
                width = if (showSelectorDialog) 1.5.dp else 1.dp,
                color = when {
                    isError -> colors.error
                    showSelectorDialog -> colors.primaryAccent
                    else -> colors.inputBorder
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { showSelectorDialog = true }
                .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (leadingIcon != null) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = if (isError) colors.error else colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedItem?.title ?: placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selectedItem != null) colors.textPrimary else colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val selectedSub = selectedItem?.subtitle
                        if (!selectedSub.isNullOrBlank()) {
                            Text(
                                text = selectedSub,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = tr("فتح الاختيار", "Open selector"),
                    tint = colors.textMuted
                )
            }
        }

        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.labelMedium,
                color = colors.error,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }

    if (showSelectorDialog) {
        var searchQuery by remember { mutableStateOf("") }
        val filtered = remember(items, searchQuery) {
            SmartSelectionHelper.filterItems(items, searchQuery)
        }

        AlertDialog(
            onDismissRequest = { showSelectorDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .width(340.dp),
            containerColor = colors.surface,
            title = {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (searchable) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    tr("ابحث هنا...", "Search here..."),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.fieldContainer,
                                unfocusedContainerColor = colors.fieldContainer,
                                focusedBorderColor = colors.primaryAccent,
                                unfocusedBorderColor = colors.inputBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(if (testTag.isNotBlank()) "${testTag}_search" else "smart_select_search")
                        )
                    }

                    if (allowQuickAdd && onQuickAdd != null) {
                        OutlinedButton(
                            onClick = {
                                showSelectorDialog = false
                                onQuickAdd()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(if (testTag.isNotBlank()) "${testTag}_quick_add" else "smart_select_quick_add")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(quickAddLabel, color = colors.primaryAccent, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tr("لا توجد نتائج مطابقة", "No matching items"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            filtered.forEach { item ->
                                val isSelected = selectedItem?.id == item.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        isSelected -> colors.primaryAccent.copy(alpha = 0.12f)
                                        !item.isSelectable -> colors.surfaceSubtle.copy(alpha = 0.7f)
                                        else -> colors.fieldContainer
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = when {
                                            isSelected -> colors.primaryAccent
                                            !item.isSelectable -> colors.border.copy(alpha = 0.5f)
                                            else -> colors.border
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .then(
                                            if (item.isSelectable) {
                                                Modifier.clickable {
                                                    onSelect(item)
                                                    showSelectorDialog = false
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .testTag(if (testTag.isNotBlank()) "${testTag}_item_${item.id}" else "smart_item_${item.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (item.isSelectable) colors.textPrimary else colors.textMuted
                                            )
                                            if (item.subtitle.isNotBlank()) {
                                                Text(
                                                    text = item.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                            if (!item.isSelectable && item.disabledReason.isNotBlank()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Lock,
                                                        contentDescription = null,
                                                        tint = colors.error,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Text(
                                                        text = item.disabledReason,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.error
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (item.badge.isNotBlank()) {
                                                StatusPill(
                                                    text = item.badge,
                                                    containerColor = if (item.isWarning) colors.errorContainer else colors.surfaceSubtle,
                                                    contentColor = if (item.isWarning) colors.error else colors.textMuted
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = tr("محدد", "Selected"),
                                                    tint = colors.primaryAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSelectorDialog = false }) {
                    Text(tr("إغلاق", "Close"), color = colors.textMuted)
                }
            }
        )
    }
}
