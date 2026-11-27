package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ContactExportTemplateEntity
import com.example.data.local.TenantEntity
import com.example.domain.contacts.ContactExportContextOption
import com.example.domain.contacts.ContactExportEngine
import com.example.domain.contacts.ContactExportIntentBuilder
import com.example.domain.contacts.ContactPatternField
import com.example.domain.contacts.ContactTemplateVariable
import com.example.domain.contacts.RenderedContactExport
import com.example.localization.lLang
import com.example.localization.tr
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContactExportPreviewSheet(
    tenant: TenantEntity,
    uiState: MainUiState,
    onDismiss: () -> Unit,
    onOpenManageTemplates: (() -> Unit)? = null,
    onLaunchInsertIntent: ((Intent) -> Boolean)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val currency = uiState.settings.currencySymbol

    val resolution = remember(
        tenant,
        uiState.properties,
        uiState.units,
        uiState.paymentSchedules,
        uiState.personUnitRoles,
        currency
    ) {
        ContactExportEngine.resolveTenantContexts(
            tenant = tenant,
            properties = uiState.properties,
            units = uiState.units,
            paymentSchedules = uiState.paymentSchedules,
            personUnitRoles = uiState.personUnitRoles,
            currencySymbol = currency
        )
    }

    var selectedOptionId by remember(tenant.id, resolution.options) {
        mutableStateOf(resolution.defaultSelectedOption.id)
    }
    val selectedOption = resolution.options.find { it.id == selectedOptionId }
        ?: resolution.defaultSelectedOption

    val fallbackTemplate = remember(lang) {
        ContactExportTemplateEntity(
            id = -1L,
            name = lLang(lang, "النموذج الافتراضي", "Default Template"),
            namePattern = "{tenant_name} - {unit_no}",
            companyPattern = "{building_name} - {neighborhood}",
            notesPattern = lLang(
                lang,
                "الإيجار: {rent_amount}\nبداية العقد: {start_date_short}",
                "Rent: {rent_amount}\nLease Start: {start_date_short}"
            ),
            phonePattern = "{phone}",
            isDefault = true
        )
    }

    val templates = remember(uiState.contactExportTemplates, fallbackTemplate) {
        uiState.contactExportTemplates.ifEmpty { listOf(fallbackTemplate) }
    }

    var selectedTemplateId by remember(templates) {
        mutableStateOf((templates.firstOrNull { it.isDefault } ?: templates.first()).id)
    }
    LaunchedEffect(templates) {
        if (templates.none { it.id == selectedTemplateId }) {
            selectedTemplateId = (templates.firstOrNull { it.isDefault } ?: templates.first()).id
        }
    }

    val selectedTemplate = templates.find { it.id == selectedTemplateId }
        ?: templates.firstOrNull { it.isDefault }
        ?: templates.first()

    val rendered = remember(selectedTemplate, selectedOption) {
        ContactExportEngine.renderTemplate(selectedTemplate, selectedOption)
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(colors.primaryAccent.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContactPhone,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = tr("تصدير إلى جهات الاتصال", "Export to Contacts"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = tenant.fullName,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onOpenManageTemplates != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenManageTemplates()
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("contact_export_manage_templates_btn")
                ) {
                    Text(tr("إدارة النماذج", "Templates"), color = colors.primaryAccent)
                }
            }
        }

        if (resolution.requiresExplicitSelection) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.amberBackground,
                border = BorderStroke(1.dp, colors.amberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = colors.amberText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tr(
                                "المستأجر مرتبط بأكثر من وحدة أو عقد؛ اختر السجل المطلوب تصديره:",
                                "Tenant has multiple units or contracts; select which record to export:"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.amberText
                        )
                    }
                    EmeraldDropdownSelector(
                        label = tr("الوحدة / العقد", "Unit / Contract"),
                        selectedText = selectedOption.localizedDisplayLabel(lang),
                        options = resolution.options,
                        optionLabel = { it.localizedDisplayLabel(lang) },
                        onSelect = { selectedOptionId = it.id },
                        testTag = "contact_export_context_selector"
                    )
                }
            }
        }

        val notices = remember(selectedOption, rendered, lang) {
            buildList {
                if (!selectedOption.hasFormalContract) {
                    add(
                        lLang(
                            lang,
                            "لا يوجد عقد إيجار رسمي مسجل لهذا المستأجر؛ ستبقى حقول العقد فارغة.",
                            "No formal lease contract recorded for this tenant; contract fields remain empty."
                        )
                    )
                } else if (selectedOption.hasMissingStartDate) {
                    add(
                        lLang(
                            lang,
                            "تاريخ بداية العقد غير مسجل؛ تم ترك تاريخ البداية المختصر فارغاً.",
                            "Contract start date is not recorded; short start date left empty."
                        )
                    )
                }
                if (selectedOption.hasMissingPhone) {
                    add(
                        lLang(
                            lang,
                            "لا يوجد رقم هاتف مسجل لهذا المستأجر.",
                            "No phone number recorded for this tenant."
                        )
                    )
                }
                if (rendered.unknownPlaceholders.isNotEmpty()) {
                    add(
                        lLang(
                            lang,
                            "تنبيه: النموذج يحتوي على متغيرات غير معروفة: ${rendered.unknownPlaceholders.joinToString("، ")}",
                            "Warning: Template contains unknown placeholders: ${rendered.unknownPlaceholders.joinToString(", ")}"
                        )
                    )
                }
            }
        }

        if (notices.isNotEmpty()) {
            val hasUnknownVars = rendered.unknownPlaceholders.isNotEmpty()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (hasUnknownVars) colors.errorContainer else colors.amberBackground,
                border = BorderStroke(1.dp, if (hasUnknownVars) colors.error else colors.amberBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contact_export_notices_banner")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    notices.forEach { msg ->
                        Text(
                            text = "• $msg",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasUnknownVars) colors.error else colors.amberText
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = tr("اختر نموذج التصدير", "Select Export Template"),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                templates.forEach { tpl ->
                    val selected = tpl.id == selectedTemplate.id
                    FilterChip(
                        selected = selected,
                        onClick = { selectedTemplateId = tpl.id },
                        label = {
                            val labelText = if (tpl.isDefault) {
                                "${tpl.name} (${lLang(lang, "افتراضي", "Default")})"
                            } else {
                                tpl.name
                            }
                            Text(labelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primaryAccent.copy(alpha = 0.16f),
                            selectedLabelColor = colors.primaryAccent,
                            selectedLeadingIconColor = colors.primaryAccent
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("contact_export_template_chip_${tpl.id}")
                    )
                }
            }
        }

        ContactPreviewCard(
            rendered = rendered,
            modifier = Modifier.testTag("contact_export_preview_card")
        )

        Button(
            onClick = {
                val intent = ContactExportIntentBuilder.buildInsertContactIntent(rendered)
                val launched = onLaunchInsertIntent?.invoke(intent)
                    ?: ContactExportIntentBuilder.launchInsertContact(context, rendered)
                if (launched) {
                    onDismiss()
                } else {
                    Toast.makeText(
                        context,
                        lLang(lang, "تعذر فتح تطبيق جهات الاتصال على هذا الجهاز", "Unable to open Contacts app on this device"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("open_android_contacts_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.ContactPhone,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tr("فتح جهات الاتصال", "Open Contacts"),
                color = colors.onPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("contact_export_cancel_button")
        ) {
            Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
        }
    }
}

@Composable
private fun ContactPreviewCard(
    rendered: RenderedContactExport,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val emptyLabel = lLang(lang, "فارغ", "Empty")

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.canvasBg,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = tr("معاينة بيانات جهة الاتصال", "Contact Preview"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.primaryAccent
            )
            ContactPreviewFieldRow(
                label = tr("الاسم (NAME)", "Name"),
                value = rendered.name,
                emptyLabel = emptyLabel,
                valueTag = "contact_export_preview_name"
            )
            ContactPreviewFieldRow(
                label = tr("الشركة / المبنى (COMPANY)", "Company"),
                value = rendered.company,
                emptyLabel = emptyLabel,
                valueTag = "contact_export_preview_company"
            )
            ContactPreviewFieldRow(
                label = tr("الهاتف (PHONE)", "Phone"),
                value = rendered.phone,
                emptyLabel = lLang(lang, "غير متوفر", "Not available"),
                valueTag = "contact_export_preview_phone"
            )
            ContactPreviewFieldRow(
                label = tr("الملاحظات (NOTES)", "Notes"),
                value = rendered.notes,
                emptyLabel = emptyLabel,
                valueTag = "contact_export_preview_notes"
            )
        }
    }
}

@Composable
private fun ContactPreviewFieldRow(
    label: String,
    value: String,
    emptyLabel: String,
    valueTag: String
) {
    val colors = AppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted
        )
        Text(
            text = value.ifBlank { emptyLabel },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (value.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
            color = if (value.isNotBlank()) colors.textPrimary else colors.textMuted,
            modifier = Modifier.testTag(valueTag)
        )
    }
}

fun LazyListScope.contactExportTemplatesSection(
    templates: List<ContactExportTemplateEntity>,
    previewContext: ContactExportContextOption,
    lang: String,
    onAddTemplate: () -> Unit,
    onEditTemplate: (ContactExportTemplateEntity) -> Unit,
    onDuplicateTemplate: (ContactExportTemplateEntity) -> Unit,
    onSetDefaultTemplate: (ContactExportTemplateEntity) -> Unit,
    onRequestDeleteTemplate: (ContactExportTemplateEntity) -> Unit
) {
    item(key = "contact_export_section_header") {
        val colors = AppColors.current
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("contact_export_templates_section")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContactPhone,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = lLang(lang, "نماذج تصدير جهات الاتصال", "Contact Export Templates"),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = lLang(
                            lang,
                            "تخصيص تنسيق الاسم والشركة والهاتف والملاحظات عند حفظ المستأجر في جهات اتصال Android",
                            "Customize Name, Company, Phone, and Notes format when exporting tenants to Android Contacts"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onAddTemplate,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("add_contact_export_template_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(lLang(lang, "نموذج جديد", "New"), color = colors.onPrimary)
                }
            }
        }
    }

    if (templates.isEmpty()) {
        item(key = "contact_export_section_empty") {
            EmptyStateCard(
                icon = Icons.Rounded.ContactPhone,
                title = lLang(lang, "لا توجد نماذج تصدير جهات اتصال", "No Contact Export Templates"),
                subtitle = lLang(
                    lang,
                    "أنشئ نموذجاً مخصصاً لتصدير بيانات المستأجرين إلى جهات الاتصال.",
                    "Create a custom template to export tenant details to Android Contacts."
                ),
                actionLabel = lLang(lang, "إنشاء نموذج", "Create Template"),
                onActionClick = onAddTemplate
            )
        }
    } else {
        items(templates, key = { "contact_tpl_${it.id}" }) { tpl ->
            ContactExportTemplateCard(
                template = tpl,
                previewContext = previewContext,
                lang = lang,
                onEdit = { onEditTemplate(tpl) },
                onDuplicate = { onDuplicateTemplate(tpl) },
                onSetDefault = { onSetDefaultTemplate(tpl) },
                onDelete = { onRequestDeleteTemplate(tpl) }
            )
        }
    }
}

@Composable
private fun ContactExportTemplateCard(
    template: ContactExportTemplateEntity,
    previewContext: ContactExportContextOption,
    lang: String,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppColors.current
    val rendered = remember(template, previewContext) {
        ContactExportEngine.renderTemplate(template, previewContext)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(
            width = if (template.isDefault) 1.5.dp else 1.dp,
            color = if (template.isDefault) colors.primaryAccent else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_export_template_card_${template.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (template.isDefault) {
                    StatusPill(
                        text = lLang(lang, "افتراضي", "Default"),
                        containerColor = colors.primaryAccent.copy(alpha = 0.14f),
                        contentColor = colors.primaryAccent
                    )
                }
            }

            if (rendered.unknownPlaceholders.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.errorContainer,
                    border = BorderStroke(1.dp, colors.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = lLang(
                            lang,
                            "متغيرات غير معروفة: ${rendered.unknownPlaceholders.joinToString("، ")}",
                            "Unknown variables: ${rendered.unknownPlaceholders.joinToString(", ")}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.canvasBg,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (rendered.name.isNotBlank()) {
                        Text(
                            text = "${lLang(lang, "الاسم", "Name")}: ${rendered.name}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                    if (rendered.company.isNotBlank()) {
                        Text(
                            text = "${lLang(lang, "الشركة", "Company")}: ${rendered.company}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                    if (rendered.phone.isNotBlank()) {
                        Text(
                            text = "${lLang(lang, "الهاتف", "Phone")}: ${rendered.phone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                    if (rendered.notes.isNotBlank()) {
                        Text(
                            text = "${lLang(lang, "الملاحظات", "Notes")}:\n${rendered.notes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!template.isDefault) {
                    OutlinedButton(
                        onClick = onSetDefault,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("contact_tpl_set_default_${template.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = lLang(lang, "تعيين كافتراضي", "Set Default"),
                            color = colors.primaryAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = lLang(lang, "النموذج الافتراضي للتصدير", "Active default template"),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primaryAccent
                        )
                    }
                }

                IconButton(
                    onClick = onDuplicate,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("contact_tpl_duplicate_${template.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = lLang(lang, "نسخ النموذج", "Duplicate template"),
                        tint = colors.primaryAccent
                    )
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("contact_tpl_edit_${template.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = lLang(lang, "تعديل النموذج", "Edit template"),
                        tint = colors.primaryAccent
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("contact_tpl_delete_${template.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = lLang(lang, "حذف النموذج", "Delete template"),
                        tint = if (template.isDefault) colors.textMuted else colors.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContactExportTemplateEditorSheet(
    existing: ContactExportTemplateEntity?,
    previewContext: ContactExportContextOption,
    onDismiss: () -> Unit,
    onSave: (ContactExportTemplateEntity) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current

    var templateName by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var namePattern by remember(existing) {
        mutableStateOf(
            TextFieldValue(
                text = existing?.namePattern ?: "{tenant_name} - {unit_no}",
                selection = TextRange((existing?.namePattern ?: "{tenant_name} - {unit_no}").length)
            )
        )
    }
    var companyPattern by remember(existing) {
        mutableStateOf(
            TextFieldValue(
                text = existing?.companyPattern ?: "{building_name} - {neighborhood}",
                selection = TextRange((existing?.companyPattern ?: "{building_name} - {neighborhood}").length)
            )
        )
    }
    var phonePattern by remember(existing) {
        mutableStateOf(
            TextFieldValue(
                text = existing?.phonePattern ?: "{phone}",
                selection = TextRange((existing?.phonePattern ?: "{phone}").length)
            )
        )
    }
    var notesPattern by remember(existing) {
        val initialNotes = existing?.notesPattern ?: lLang(
            lang,
            "الإيجار: {rent_amount}\nبداية العقد: {start_date_short}",
            "Rent: {rent_amount}\nLease Start: {start_date_short}"
        )
        mutableStateOf(
            TextFieldValue(
                text = initialNotes,
                selection = TextRange(initialNotes.length)
            )
        )
    }
    var isDefault by remember(existing) { mutableStateOf(existing?.isDefault ?: false) }
    var activeField by remember { mutableStateOf(ContactPatternField.NAME) }
    var attemptedSaveBlankName by remember { mutableStateOf(false) }

    fun insertIntoActiveField(insertion: String) {
        fun splice(current: TextFieldValue): TextFieldValue {
            val start = current.selection.min.coerceIn(0, current.text.length)
            val end = current.selection.max.coerceIn(start, current.text.length)
            val updated = current.text.substring(0, start) + insertion + current.text.substring(end)
            val newCursor = start + insertion.length
            return TextFieldValue(text = updated, selection = TextRange(newCursor))
        }
        when (activeField) {
            ContactPatternField.NAME -> namePattern = splice(namePattern)
            ContactPatternField.COMPANY -> companyPattern = splice(companyPattern)
            ContactPatternField.PHONE -> phonePattern = splice(phonePattern)
            ContactPatternField.NOTES -> notesPattern = splice(notesPattern)
        }
    }

    val draftTemplate = remember(
        existing,
        templateName,
        namePattern.text,
        companyPattern.text,
        notesPattern.text,
        phonePattern.text,
        isDefault
    ) {
        ContactExportTemplateEntity(
            id = existing?.id ?: 0L,
            name = templateName.trim().ifBlank { lLang(lang, "نموذج جديد", "New Template") },
            namePattern = namePattern.text,
            companyPattern = companyPattern.text,
            notesPattern = notesPattern.text,
            phonePattern = phonePattern.text,
            isDefault = isDefault
        )
    }

    val liveRendered = remember(draftTemplate, previewContext) {
        ContactExportEngine.renderTemplate(draftTemplate, previewContext)
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (existing == null) {
                tr("إنشاء نموذج تصدير جهات اتصال", "New Contact Export Template")
            } else {
                tr("تعديل نموذج تصدير جهات الاتصال", "Edit Contact Export Template")
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )

        OutlinedTextField(
            value = templateName,
            onValueChange = {
                templateName = it
                if (it.isNotBlank()) attemptedSaveBlankName = false
            },
            label = { Text(tr("اسم النموذج *", "Template Name *")) },
            placeholder = { Text(tr("مثال: نموذج المكتب التفصيلي", "e.g., Detailed Office Template")) },
            singleLine = true,
            isError = attemptedSaveBlankName && templateName.isBlank(),
            supportingText = if (attemptedSaveBlankName && templateName.isBlank()) {
                { Text(tr("أدخل اسم النموذج أولاً", "Please enter a template name")) }
            } else null,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primaryAccent,
                unfocusedBorderColor = colors.border
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("contact_tpl_name_input")
        )

        // Variable Chips & Formatting Palette (inserts into active field at cursor)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.canvasBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = lLang(
                        lang,
                        "اضغط لإدراج متغير في الحقل النشط: ${activeField.localizedLabel(lang)}",
                        "Tap to insert variable into active field: ${activeField.localizedLabel(lang)}"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primaryAccent
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ContactTemplateVariable.entries.forEach { variable ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.primaryAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clickable { insertIntoActiveField(variable.token) }
                                .testTag("var_chip_${variable.key}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = variable.localizedLabel(lang),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primaryAccent
                                )
                                Text(
                                    text = variable.token,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }

                Text(
                    text = tr("فواصل وتنسيق سريع", "Quick Separators & Formatting"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val formatControls = listOf(
                        Triple(" - ", tr("فاصل -", "Dash -"), "format_chip_dash"),
                        Triple(" | ", tr("فاصل |", "Pipe |"), "format_chip_pipe"),
                        Triple(" ", tr("مسافة", "Space"), "format_chip_space"),
                        Triple("\n", tr("سطر جديد", "Newline"), "format_chip_newline")
                    )
                    formatControls.forEach { (valueToInsert, label, tag) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clickable { insertIntoActiveField(valueToInsert) }
                                .testTag(tag)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        PatternTextField(
            field = ContactPatternField.NAME,
            value = namePattern,
            onValueChange = { namePattern = it },
            isActive = activeField == ContactPatternField.NAME,
            onFocused = { activeField = ContactPatternField.NAME },
            singleLine = true,
            testTag = "contact_tpl_pattern_name"
        )

        PatternTextField(
            field = ContactPatternField.COMPANY,
            value = companyPattern,
            onValueChange = { companyPattern = it },
            isActive = activeField == ContactPatternField.COMPANY,
            onFocused = { activeField = ContactPatternField.COMPANY },
            singleLine = true,
            testTag = "contact_tpl_pattern_company"
        )

        PatternTextField(
            field = ContactPatternField.PHONE,
            value = phonePattern,
            onValueChange = { phonePattern = it },
            isActive = activeField == ContactPatternField.PHONE,
            onFocused = { activeField = ContactPatternField.PHONE },
            singleLine = true,
            testTag = "contact_tpl_pattern_phone"
        )

        PatternTextField(
            field = ContactPatternField.NOTES,
            value = notesPattern,
            onValueChange = { notesPattern = it },
            isActive = activeField == ContactPatternField.NOTES,
            onFocused = { activeField = ContactPatternField.NOTES },
            singleLine = false,
            minLines = 3,
            testTag = "contact_tpl_pattern_notes"
        )

        if (liveRendered.unknownPlaceholders.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.errorContainer,
                border = BorderStroke(1.dp, colors.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contact_tpl_unknown_var_warning")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = lLang(
                            lang,
                            "تم اكتشاف متغيرات غير معروفة: ${liveRendered.unknownPlaceholders.joinToString("، ")}. استخدم المتغيرات المدعومة أعلاه.",
                            "Unrecognized variable(s) detected: ${liveRendered.unknownPlaceholders.joinToString(", ")}. Use the supported variables above."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("تعيين كنموذج افتراضي", "Set as Default Template"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                )
                if (existing?.isDefault == true) {
                    Text(
                        text = tr(
                            "هذا هو النموذج الافتراضي الحالي؛ لتبديله عيّن نموذجاً آخر كافتراضي",
                            "Current default template; set another template as default to switch"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
            Switch(
                checked = isDefault,
                onCheckedChange = { checked ->
                    if (existing?.isDefault != true) {
                        isDefault = checked
                    }
                },
                enabled = existing?.isDefault != true,
                modifier = Modifier.testTag("contact_tpl_default_switch")
            )
        }

        ContactPreviewCard(
            rendered = liveRendered,
            modifier = Modifier.testTag("contact_tpl_editor_preview")
        )

        Button(
            onClick = {
                if (templateName.isBlank()) {
                    attemptedSaveBlankName = true
                    return@Button
                }
                onSave(
                    ContactExportTemplateEntity(
                        id = existing?.id ?: 0L,
                        name = templateName.trim(),
                        namePattern = namePattern.text,
                        companyPattern = companyPattern.text,
                        notesPattern = notesPattern.text,
                        phonePattern = phonePattern.text,
                        isDefault = isDefault,
                        createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("contact_tpl_save_button")
        ) {
            Text(tr("حفظ النموذج", "Save Template"), color = colors.onPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PatternTextField(
    field: ContactPatternField,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    isActive: Boolean,
    onFocused: () -> Unit,
    singleLine: Boolean,
    minLines: Int = 1,
    testTag: String
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(field.localizedLabel(lang)) },
        singleLine = singleLine,
        minLines = minLines,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.primaryAccent,
            unfocusedBorderColor = if (isActive) colors.primaryAccent.copy(alpha = 0.6f) else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { if (it.isFocused) onFocused() }
            .testTag(testTag)
    )
}

@Composable
fun ContactTemplateDeleteDialog(
    template: ContactExportTemplateEntity,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    if (template.isDefault) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(tr("تعذر حذف النموذج الافتراضي", "Cannot Delete Default Template")) },
            text = {
                Text(
                    tr(
                        "لا يمكن حذف النموذج «${template.name}» لأنه النموذج الافتراضي الحالي. قم بتعيين نموذج آخر كافتراضي أولاً.",
                        "Cannot delete \"${template.name}\" because it is currently the default template. Assign another default template first."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("contact_tpl_default_delete_ok_button")
                ) {
                    Text(tr("حسناً", "OK"), color = colors.primaryAccent)
                }
            },
            modifier = Modifier.testTag("contact_tpl_default_delete_blocked_dialog")
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(tr("تأكيد حذف النموذج", "Confirm Template Deletion")) },
            text = {
                Text(
                    tr(
                        "هل أنت متأكد من حذف نموذج التصدير «${template.name}»؟",
                        "Are you sure you want to delete contact export template \"${template.name}\"?"
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDelete,
                    modifier = Modifier.testTag("contact_tpl_confirm_delete_button")
                ) {
                    Text(tr("حذف", "Delete"), color = colors.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("contact_tpl_cancel_delete_button")
                ) {
                    Text(lLang(lang, "إلغاء", "Cancel"), color = colors.textMuted)
                }
            },
            modifier = Modifier.testTag("contact_tpl_confirm_delete_dialog")
        )
    }
}
