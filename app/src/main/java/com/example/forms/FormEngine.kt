package com.example.forms

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FormSessionStatus(
    val arabicLabel: String,
    val englishLabel: String
) {
    DRAFT("مسودة", "Draft"),
    IN_PROGRESS("قيد الاستكمال", "In Progress"),
    COMPLETED("مكتمل", "Completed"),
    APPROVED("معتمد", "Approved");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

data class FormEngineState(
    val snapshot: FormDataSnapshot,
    val visibleSectionIds: Set<String>,
    val visibleFields: List<FormFieldSchema>,
    val focusLinks: Map<String, FocusChainLink>,
    val validationResult: FormValidationResult,
    val hasAttemptedSubmit: Boolean,
    val isDirty: Boolean,
    val isSubmitting: Boolean,
    val status: FormSessionStatus
)

class FormEngine(
    val schema: FormSchema,
    initialSnapshot: FormDataSnapshot = FormDataSnapshot(),
    val isEditMode: Boolean = false
) {
    private var baselineSnapshot: FormDataSnapshot = initialSnapshot

    private val _state = MutableStateFlow(
        buildState(
            snapshot = initialSnapshot,
            hasAttemptedSubmit = false,
            isDirty = false,
            isSubmitting = false,
            explicitStatus = if (isEditMode) FormSessionStatus.IN_PROGRESS else FormSessionStatus.DRAFT
        )
    )
    val state: StateFlow<FormEngineState> = _state.asStateFlow()

    val currentSnapshot: FormDataSnapshot
        get() = _state.value.snapshot

    fun updateValue(key: String, value: Any?) {
        val prev = _state.value
        val nextSnapshot = prev.snapshot.withValue(key, value)
        publishSnapshot(nextSnapshot, prev)
    }

    fun updateValues(updates: Map<String, Any?>) {
        val prev = _state.value
        val nextSnapshot = prev.snapshot.withValues(updates)
        publishSnapshot(nextSnapshot, prev)
    }

    fun setAttachments(key: String, attachments: List<FormAttachment>) {
        val prev = _state.value
        val nextSnapshot = prev.snapshot.withAttachments(key, attachments)
        publishSnapshot(nextSnapshot, prev)
    }

    fun addAttachment(key: String, attachment: FormAttachment) {
        val current = _state.value.snapshot.attachmentsFor(key)
        setAttachments(key, current + attachment)
    }

    fun removeAttachment(key: String, attachmentId: String) {
        val current = _state.value.snapshot.attachmentsFor(key)
        setAttachments(key, current.filterNot { it.id == attachmentId })
    }

    fun validate(markAttempted: Boolean = true): FormValidationResult {
        val prev = _state.value
        val nextAttempted = prev.hasAttemptedSubmit || markAttempted
        val nextState = buildState(
            snapshot = prev.snapshot,
            hasAttemptedSubmit = nextAttempted,
            isDirty = prev.isDirty,
            isSubmitting = prev.isSubmitting,
            explicitStatus = null
        )
        _state.value = nextState
        return nextState.validationResult
    }

    fun submit(
        onInvalid: ((FormValidationResult) -> Unit)? = null,
        onValid: (FormDataSnapshot) -> Unit
    ): FormValidationResult {
        val prev = _state.value
        if (prev.isSubmitting) {
            return prev.validationResult
        }

        val validation = ValidationEngine.validate(schema, prev.snapshot)
        if (!validation.isValid) {
            _state.value = buildState(
                snapshot = prev.snapshot,
                hasAttemptedSubmit = true,
                isDirty = prev.isDirty,
                isSubmitting = false,
                explicitStatus = null,
                precomputedValidation = validation
            )
            onInvalid?.invoke(validation)
            return validation
        }

        _state.value = buildState(
            snapshot = prev.snapshot,
            hasAttemptedSubmit = true,
            isDirty = prev.isDirty,
            isSubmitting = true,
            explicitStatus = FormSessionStatus.APPROVED,
            precomputedValidation = validation
        )
        try {
            onValid(prev.snapshot)
        } finally {
            // Leave status clean if host keeps dialog open cleanly or re-triggers validation after async error.
            _state.value = _state.value.copy(isSubmitting = false)
        }
        return validation
    }

    fun finishSubmitting() {
        _state.value = _state.value.copy(isSubmitting = false)
    }

    fun reset(newBaseline: FormDataSnapshot = baselineSnapshot) {
        baselineSnapshot = newBaseline
        _state.value = buildState(
            snapshot = newBaseline,
            hasAttemptedSubmit = false,
            isDirty = false,
            isSubmitting = false,
            explicitStatus = if (isEditMode) FormSessionStatus.IN_PROGRESS else FormSessionStatus.DRAFT
        )
    }

    private fun publishSnapshot(nextSnapshot: FormDataSnapshot, prev: FormEngineState) {
        val dirty = FormDataManager.hasChanges(baselineSnapshot, nextSnapshot)
        _state.value = buildState(
            snapshot = nextSnapshot,
            hasAttemptedSubmit = prev.hasAttemptedSubmit,
            isDirty = dirty,
            isSubmitting = prev.isSubmitting,
            explicitStatus = null
        )
    }

    private fun buildState(
        snapshot: FormDataSnapshot,
        hasAttemptedSubmit: Boolean,
        isDirty: Boolean,
        isSubmitting: Boolean,
        explicitStatus: FormSessionStatus?,
        precomputedValidation: FormValidationResult? = null
    ): FormEngineState {
        val visibleSections = DynamicVisibilityRules.visibleSectionIds(schema, snapshot)
        val visibleFields = DynamicVisibilityRules.visibleFields(schema, snapshot)
        val focusLinks = DynamicVisibilityRules.resolveFocusLinks(visibleFields)
        val validation = precomputedValidation ?: ValidationEngine.validate(schema, snapshot)
        val resolvedStatus = explicitStatus ?: when {
            validation.isValid && isDirty -> FormSessionStatus.COMPLETED
            isDirty || isEditMode -> FormSessionStatus.IN_PROGRESS
            else -> FormSessionStatus.DRAFT
        }
        return FormEngineState(
            snapshot = snapshot,
            visibleSectionIds = visibleSections,
            visibleFields = visibleFields,
            focusLinks = focusLinks,
            validationResult = validation,
            hasAttemptedSubmit = hasAttemptedSubmit,
            isDirty = isDirty,
            isSubmitting = isSubmitting,
            status = resolvedStatus
        )
    }
}
