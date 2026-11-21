package com.example.forms

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.localization.tr
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.MoneyFieldComponent
import com.example.ui.components.safeRequestFocus
import com.example.ui.screens.DatePickerField
import com.example.ui.theme.LocalAppLanguage

data class SmartSelectionFieldBinding(
    val items: List<SmartSelectableItem>,
    val selectedId: String?,
    val onSelect: (SmartSelectableItem) -> Unit,
    val searchable: Boolean = true,
    val onQuickAdd: (() -> Unit)? = null
)

data class AttachmentFieldBinding(
    val onPickImageUri: (Uri) -> Unit,
    val onPickDocumentUri: ((Uri) -> Unit)? = null,
    val onRemove: (FormAttachment) -> Unit = {},
    val imageOnly: Boolean = false
)

@Composable
fun FormRenderer(
    engine: FormEngine,
    modifier: Modifier = Modifier,
    showStatusPill: Boolean = false,
    showFieldInlineErrors: Boolean = false,
    headerSubtitle: String = "",
    smartSelectionBindings: Map<String, SmartSelectionFieldBinding> = emptyMap(),
    attachmentBindings: Map<String, AttachmentFieldBinding> = emptyMap(),
    onCustomFieldContent: (@Composable (FormFieldSchema, FormEngineState) -> Unit)? = null,
    onValueChangedHook: ((key: String, newValue: Any?) -> Unit)? = null,
    onInvalidSubmit: ((FormValidationResult) -> Unit)? = null,
    onSubmitValid: (FormDataSnapshot) -> Unit
) {
    val lang = LocalAppLanguage.current
    val state by engine.state.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val focusRequesters = remember(engine.schema.id) {
        mutableStateMapOf<String, FocusRequester>()
    }
    fun requesterFor(key: String): FocusRequester =
        focusRequesters.getOrPut(key) { FocusRequester() }

    var activeDateField by remember { mutableStateOf<FormFieldSchema?>(null) }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FormHeaderBlock(
                title = engine.schema.resolveTitle(engine.isEditMode, lang),
                subtitle = headerSubtitle,
                statusBadge = if (showStatusPill) state.status.localizedLabel(lang) else null
            )

            engine.schema.sections.forEach { section ->
                if (section.id !in state.visibleSectionIds) return@forEach
                val sectionFields = state.visibleFields.filter { it.sectionId == section.id }
                if (sectionFields.isEmpty()) return@forEach

                val renderSectionBody: @Composable () -> Unit = {
                    RenderFieldsWithRowGroups(
                        fields = sectionFields,
                        engine = engine,
                        state = state,
                        lang = lang,
                        showInlineErrors = showFieldInlineErrors,
                        requesterFor = ::requesterFor,
                        smartSelectionBindings = smartSelectionBindings,
                        attachmentBindings = attachmentBindings,
                        onOpenDateField = { activeDateField = it },
                        onCustomFieldContent = onCustomFieldContent,
                        onValueChangedHook = onValueChangedHook,
                        onDoneAction = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    )
                }

                if (section.isGlassCard) {
                    FormGlassSectionCard(
                        isHighlightedAccent = section.isHighlightedAccent,
                        title = if (lang == "en") section.titleEn else section.titleAr,
                        subtitle = if (lang == "en") section.subtitleEn else section.subtitleAr
                    ) {
                        renderSectionBody()
                    }
                } else {
                    renderSectionBody()
                }
            }

            if (state.hasAttemptedSubmit && !state.validationResult.isValid) {
                val summaryMsg = state.validationResult.firstLocalizedMessage(lang)
                if (!summaryMsg.isNullOrBlank()) {
                    FormValidationBanner(message = summaryMsg)
                }
            }

            FormPrimarySubmitButton(
                text = engine.schema.resolveSubmitLabel(engine.isEditMode, lang),
                enabled = !state.isSubmitting,
                testTag = engine.schema.submitTestTag,
                onClick = {
                    engine.submit(
                        onInvalid = { result ->
                            result.firstInvalidKey?.let { key ->
                                focusRequesters[key]?.let { safeRequestFocus(true to it) }
                            }
                            onInvalidSubmit?.invoke(result)
                        },
                        onValid = onSubmitValid
                    )
                }
            )
        }
    }

    activeDateField?.let { dateField ->
        val currentMillis = state.snapshot.longOrNull(dateField.key) ?: System.currentTimeMillis()
        EmeraldDatePickerDialog(
            title = dateField.label(lang),
            initialDateMillis = currentMillis,
            onDismiss = { activeDateField = null },
            onConfirm = { pickedMillis ->
                engine.updateValue(dateField.key, pickedMillis)
                onValueChangedHook?.invoke(dateField.key, pickedMillis)
                activeDateField = null
            }
        )
    }
}

@Composable
private fun RenderFieldsWithRowGroups(
    fields: List<FormFieldSchema>,
    engine: FormEngine,
    state: FormEngineState,
    lang: String,
    showInlineErrors: Boolean,
    requesterFor: (String) -> FocusRequester,
    smartSelectionBindings: Map<String, SmartSelectionFieldBinding>,
    attachmentBindings: Map<String, AttachmentFieldBinding>,
    onOpenDateField: (FormFieldSchema) -> Unit,
    onCustomFieldContent: (@Composable (FormFieldSchema, FormEngineState) -> Unit)?,
    onValueChangedHook: ((key: String, newValue: Any?) -> Unit)?,
    onDoneAction: () -> Unit
) {
    var index = 0
    while (index < fields.size) {
        val current = fields[index]
        val groupId = current.rowGroupId
        if (!groupId.isNullOrBlank()) {
            val grouped = mutableListOf<FormFieldSchema>()
            while (index < fields.size && fields[index].rowGroupId == groupId) {
                grouped.add(fields[index])
                index++
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                grouped.forEach { field ->
                    RenderSingleField(
                        field = field,
                        engine = engine,
                        state = state,
                        lang = lang,
                        showInlineErrors = showInlineErrors,
                        requesterFor = requesterFor,
                        smartSelectionBindings = smartSelectionBindings,
                        attachmentBindings = attachmentBindings,
                        onOpenDateField = onOpenDateField,
                        onCustomFieldContent = onCustomFieldContent,
                        onValueChangedHook = onValueChangedHook,
                        onDoneAction = onDoneAction,
                        modifier = Modifier.weight(field.rowWeight.coerceAtLeast(0.1f))
                    )
                }
            }
        } else {
            RenderSingleField(
                field = current,
                engine = engine,
                state = state,
                lang = lang,
                showInlineErrors = showInlineErrors,
                requesterFor = requesterFor,
                smartSelectionBindings = smartSelectionBindings,
                attachmentBindings = attachmentBindings,
                onOpenDateField = onOpenDateField,
                onCustomFieldContent = onCustomFieldContent,
                onValueChangedHook = onValueChangedHook,
                onDoneAction = onDoneAction,
                modifier = Modifier.fillMaxWidth()
            )
            index++
        }
    }
}

@Composable
private fun RenderSingleField(
    field: FormFieldSchema,
    engine: FormEngine,
    state: FormEngineState,
    lang: String,
    showInlineErrors: Boolean,
    requesterFor: (String) -> FocusRequester,
    smartSelectionBindings: Map<String, SmartSelectionFieldBinding>,
    attachmentBindings: Map<String, AttachmentFieldBinding>,
    onOpenDateField: (FormFieldSchema) -> Unit,
    onCustomFieldContent: (@Composable (FormFieldSchema, FormEngineState) -> Unit)?,
    onValueChangedHook: ((key: String, newValue: Any?) -> Unit)?,
    onDoneAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusLink = state.focusLinks[field.key]
    val imeAction = focusLink?.imeAction ?: ImeAction.Done
    val nextRequester = focusLink?.nextFocusKey?.let(requesterFor)
    val thisRequester = if (field.isKeyboardFocusableInput) requesterFor(field.key) else null
    val fieldError = if (showInlineErrors && state.hasAttemptedSubmit) {
        state.validationResult.errorsByKey[field.key]?.localized(lang)
    } else {
        null
    }

    when (field.type) {
        FormFieldType.TEXT,
        FormFieldType.MULTILINE_TEXT,
        FormFieldType.NUMBER,
        FormFieldType.INTEGER,
        FormFieldType.PHONE,
        FormFieldType.EMAIL -> {
            val kbType = when (field.type) {
                FormFieldType.NUMBER -> KeyboardType.Decimal
                FormFieldType.INTEGER -> KeyboardType.Number
                FormFieldType.PHONE -> KeyboardType.Phone
                FormFieldType.EMAIL -> KeyboardType.Email
                else -> KeyboardType.Text
            }
            val currentVal = state.snapshot.string(field.key)
            EmeraldTextField(
                value = currentVal,
                onValueChange = { incoming ->
                    val accepted = if (field.digitsOnly || field.type == FormFieldType.INTEGER) {
                        incoming.filter { it.isDigit() }
                    } else {
                        incoming
                    }
                    engine.updateValue(field.key, accepted)
                    onValueChangedHook?.invoke(field.key, accepted)
                },
                label = field.label(lang),
                placeholder = field.placeholder(lang),
                required = field.required,
                leadingIcon = field.leadingIcon,
                keyboardType = kbType,
                imeAction = imeAction,
                onImeAction = if (imeAction == ImeAction.Done) onDoneAction else null,
                focusRequester = thisRequester,
                nextFocusRequester = nextRequester,
                singleLine = field.singleLine && field.type != FormFieldType.MULTILINE_TEXT,
                readOnly = field.readOnly,
                modifier = modifier,
                testTag = field.testTag
            )
        }

        FormFieldType.MONEY -> {
            MoneyFieldComponent(
                value = state.snapshot.string(field.key),
                onValueChange = { incoming ->
                    engine.updateValue(field.key, incoming)
                    onValueChangedHook?.invoke(field.key, incoming)
                },
                label = field.label(lang),
                placeholder = field.placeholder(lang).ifBlank { "0" },
                required = field.required,
                currencySymbol = field.currencySymbol,
                leadingIcon = field.leadingIcon,
                imeAction = imeAction,
                onImeAction = if (imeAction == ImeAction.Done) onDoneAction else null,
                focusRequester = thisRequester,
                nextFocusRequester = nextRequester,
                readOnly = field.readOnly,
                isError = fieldError != null,
                errorText = fieldError,
                helperText = field.helperText(lang).takeIf { it.isNotBlank() },
                modifier = modifier,
                testTag = field.testTag
            )
        }

        FormFieldType.DATE, FormFieldType.DATE_TIME -> {
            val millis = state.snapshot.longOrNull(field.key) ?: System.currentTimeMillis()
            DatePickerField(
                label = field.label(lang),
                dateMillis = millis,
                onClick = { onOpenDateField(field) },
                modifier = modifier
            )
        }

        FormFieldType.DROPDOWN -> {
            val selectedId = state.snapshot.string(field.key)
            val selectedOpt = field.options.firstOrNull { it.id == selectedId } ?: field.options.firstOrNull()
            EmeraldDropdownSelector(
                label = field.label(lang),
                selectedText = selectedOpt?.localizedLabel(lang) ?: field.placeholder(lang),
                options = field.options,
                optionLabel = { it.localizedLabel(lang) },
                onSelect = { chosen ->
                    engine.updateValue(field.key, chosen.id)
                    onValueChangedHook?.invoke(field.key, chosen.id)
                },
                required = field.required,
                leadingIcon = field.leadingIcon,
                modifier = modifier,
                testTag = field.testTag
            )
        }

        FormFieldType.SINGLE_CHOICE_CHIPS -> {
            val selectedId = state.snapshot.string(field.key)
            FormChipsSelector(
                label = field.label(lang),
                options = field.options,
                selectedIds = if (selectedId.isBlank()) emptySet() else setOf(selectedId),
                multiSelect = false,
                onSelectSingle = { chosenId ->
                    engine.updateValue(field.key, chosenId)
                    onValueChangedHook?.invoke(field.key, chosenId)
                },
                lang = lang,
                modifier = modifier,
                testTagPrefix = field.testTag
            )
        }

        FormFieldType.MULTI_SELECT_CHIPS -> {
            val selectedSet = state.snapshot.stringSet(field.key)
            FormChipsSelector(
                label = field.label(lang),
                options = field.options,
                selectedIds = selectedSet,
                multiSelect = true,
                onToggleMulti = { toggledId ->
                    val nextSet = if (toggledId in selectedSet) selectedSet - toggledId else selectedSet + toggledId
                    engine.updateValue(field.key, nextSet)
                    onValueChangedHook?.invoke(field.key, nextSet)
                },
                lang = lang,
                modifier = modifier,
                testTagPrefix = field.testTag
            )
        }

        FormFieldType.SWITCH -> {
            val checked = state.snapshot.boolean(field.key)
            FormSwitchTile(
                title = field.label(lang),
                subtitle = field.helperText(lang),
                checked = checked,
                onCheckedChange = { next ->
                    engine.updateValue(field.key, next)
                    onValueChangedHook?.invoke(field.key, next)
                },
                leadingIcon = field.leadingIcon,
                modifier = modifier,
                testTag = field.testTag
            )
        }

        FormFieldType.SMART_ENTITY -> {
            val binding = smartSelectionBindings[field.key]
            if (binding != null) {
                val chosenItem = binding.selectedId?.let { id -> binding.items.find { it.id == id } }
                SmartSelectionField(
                    label = field.label(lang),
                    selectedItem = chosenItem,
                    items = binding.items,
                    onSelect = { chosen ->
                        engine.updateValue(field.key, chosen.id)
                        binding.onSelect(chosen)
                        onValueChangedHook?.invoke(field.key, chosen.id)
                    },
                    placeholder = field.placeholder(lang).ifBlank { tr("اختر...", "Select...") },
                    required = field.required,
                    leadingIcon = field.leadingIcon,
                    searchable = binding.searchable,
                    allowQuickAdd = field.allowQuickAdd && binding.onQuickAdd != null,
                    quickAddLabel = if (lang == "en") field.quickAddLabelEn else field.quickAddLabelAr,
                    onQuickAdd = binding.onQuickAdd,
                    isError = fieldError != null,
                    errorText = fieldError,
                    modifier = modifier,
                    testTag = field.testTag
                )
            }
        }

        FormFieldType.ATTACHMENT -> {
            val binding = attachmentBindings[field.key]
            if (binding != null) {
                FormAttachmentField(
                    label = field.label(lang),
                    attachments = state.snapshot.attachmentsFor(field.key),
                    onPickImageUri = binding.onPickImageUri,
                    onPickDocumentUri = binding.onPickDocumentUri,
                    onRemoveAttachment = binding.onRemove,
                    imageOnly = binding.imageOnly,
                    maxAttachments = field.maxAttachments,
                    modifier = modifier,
                    testTagPrefix = field.testTag.ifBlank { "attachment_${field.key}" }
                )
            }
        }

        FormFieldType.INFO_BANNER -> {
            FormInfoBannerCard(
                text = field.label(lang),
                isWarning = false,
                modifier = modifier,
                testTag = field.testTag
            )
        }

        FormFieldType.CUSTOM_CONTENT -> {
            onCustomFieldContent?.invoke(field, state)
        }
    }
}
