package com.example.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldSwitchColors
import com.example.ui.theme.AppColors

@Composable
fun FormGlassSectionCard(
    modifier: Modifier = Modifier,
    isHighlightedAccent: Boolean = false,
    title: String = "",
    subtitle: String = "",
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppColors.current
    val containerColor = when {
        isHighlightedAccent -> colors.primaryAccent.copy(alpha = if (colors.isDark) 0.12f else 0.08f)
        colors.isDark -> colors.surfaceSubtle.copy(alpha = 0.65f)
        else -> colors.fieldContainer.copy(alpha = 0.88f)
    }
    val borderColor = if (isHighlightedAccent) {
        colors.primaryAccent.copy(alpha = 0.28f)
    } else {
        colors.border.copy(alpha = 0.85f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (title.isNotBlank() || subtitle.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
fun FormHeaderBlock(
    title: String,
    subtitle: String = "",
    statusBadge: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (!statusBadge.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.testTag("form_status_pill")) {
                    StatusPill(
                        text = statusBadge,
                        containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                        contentColor = colors.primaryAccent
                    )
                }
            }
        }
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted
            )
        }
    }
}

@Composable
fun FormValidationBanner(
    message: String,
    modifier: Modifier = Modifier,
    testTag: String = "form_validation_banner"
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.errorContainer,
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium,
                color = colors.error,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun FormSwitchTile(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = AppColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                }
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = emeraldSwitchColors(),
            modifier = if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormChipsSelector(
    label: String,
    options: List<FormOption>,
    selectedIds: Set<String>,
    multiSelect: Boolean = false,
    onSelectSingle: (String) -> Unit = {},
    onToggleMulti: (String) -> Unit = {},
    lang: String,
    modifier: Modifier = Modifier,
    testTagPrefix: String = ""
) {
    val colors = AppColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            options.forEach { option ->
                val isSelected = option.id in selectedIds
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (multiSelect) onToggleMulti(option.id) else onSelectSingle(option.id)
                    },
                    label = { Text(option.localizedLabel(lang)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceSubtle,
                        labelColor = colors.textPrimary,
                        selectedContainerColor = colors.primaryAccent.copy(alpha = 0.14f),
                        selectedLabelColor = colors.primaryAccent
                    ),
                    border = emeraldFilterChipBorder(isSelected),
                    modifier = if (testTagPrefix.isNotBlank()) {
                        Modifier.testTag("${testTagPrefix}_${option.id.lowercase()}")
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}

@Composable
fun FormInfoBannerCard(
    text: String,
    isWarning: Boolean = false,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isWarning) colors.errorContainer else colors.surfaceSubtle,
        border = BorderStroke(1.dp, if (isWarning) colors.error.copy(alpha = 0.35f) else colors.border),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = if (isWarning) colors.error else colors.primaryAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (isWarning) colors.error else colors.textMuted,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun FormPrimarySubmitButton(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = AppColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Text(
            text = text,
            color = colors.onPrimary,
            style = MaterialTheme.typography.titleMedium
        )
    }
}
