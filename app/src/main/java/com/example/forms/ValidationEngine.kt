package com.example.forms

import com.example.utils.Formatters

data class FormValidationError(
    val fieldKey: String,
    val messageAr: String,
    val messageEn: String
) {
    fun localized(lang: String): String = if (lang == "en") messageEn else messageAr
}

data class FormValidationResult(
    val isValid: Boolean,
    val errorsByKey: Map<String, FormValidationError> = emptyMap(),
    val firstInvalidKey: String? = null
) {
    fun firstLocalizedMessage(lang: String): String? =
        firstInvalidKey?.let { errorsByKey[it]?.localized(lang) }
}

object ValidationEngine {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validate(schema: FormSchema, snapshot: FormDataSnapshot): FormValidationResult {
        val visibleFields = DynamicVisibilityRules.visibleFields(schema, snapshot)
        val errors = LinkedHashMap<String, FormValidationError>()
        var firstInvalid: String? = null

        for (field in visibleFields) {
            val fieldError = validateField(field, snapshot)
            if (fieldError != null) {
                errors[field.key] = fieldError
                if (firstInvalid == null) {
                    firstInvalid = field.key
                }
            }
        }

        return FormValidationResult(
            isValid = errors.isEmpty(),
            errorsByKey = errors,
            firstInvalidKey = firstInvalid
        )
    }

    fun validateField(field: FormFieldSchema, snapshot: FormDataSnapshot): FormValidationError? {
        if (field.required) {
            val missing = isMissingValue(field, snapshot)
            if (missing) {
                val explicitReq = field.validationRules.filterIsInstance<ValidationRule.Required>().firstOrNull()
                val msgAr = explicitReq?.messageAr?.takeIf { it.isNotBlank() }
                    ?: "يرجى إكمال حقل: ${field.labelAr}"
                val msgEn = explicitReq?.messageEn?.takeIf { it.isNotBlank() }
                    ?: "Please complete: ${field.labelEn}"
                return FormValidationError(field.key, msgAr, msgEn)
            }
        }

        for (rule in field.validationRules) {
            when (rule) {
                is ValidationRule.Required -> {
                    if (isMissingValue(field, snapshot)) {
                        val msgAr = rule.messageAr.ifBlank { "يرجى إكمال حقل: ${field.labelAr}" }
                        val msgEn = rule.messageEn.ifBlank { "Please complete: ${field.labelEn}" }
                        return FormValidationError(field.key, msgAr, msgEn)
                    }
                }
                is ValidationRule.PositiveDouble -> {
                    val raw = snapshot.trimmedString(field.key)
                    if (raw.isNotEmpty() || field.required) {
                        val parsed = snapshot.doubleOrNull(field.key)
                        if (parsed == null || parsed <= 0.0) {
                            return FormValidationError(field.key, rule.messageAr, rule.messageEn)
                        }
                    }
                }
                is ValidationRule.NonNegativeDouble -> {
                    val raw = snapshot.trimmedString(field.key)
                    if (raw.isNotEmpty()) {
                        val parsed = snapshot.doubleOrNull(field.key)
                        if (parsed == null || parsed < 0.0) {
                            return FormValidationError(field.key, rule.messageAr, rule.messageEn)
                        }
                    }
                }
                is ValidationRule.MinInt -> {
                    val raw = snapshot.trimmedString(field.key)
                    if (raw.isNotEmpty() || field.required) {
                        val parsed = snapshot.intOrNull(field.key)
                        if (parsed == null || parsed < rule.min) {
                            return FormValidationError(field.key, rule.messageAr, rule.messageEn)
                        }
                    }
                }
                is ValidationRule.MaxInt -> {
                    val parsed = snapshot.intOrNull(field.key)
                    if (parsed != null && parsed > rule.max) {
                        return FormValidationError(field.key, rule.messageAr, rule.messageEn)
                    }
                }
                is ValidationRule.PhoneFormat -> {
                    val raw = Formatters.toLatinDigits(snapshot.trimmedString(field.key))
                    if (raw.isNotEmpty()) {
                        val digits = raw.filter { it.isDigit() }
                        if (digits.length < 7 || digits.length > 15) {
                            return FormValidationError(field.key, rule.messageAr, rule.messageEn)
                        }
                    }
                }
                is ValidationRule.EmailFormat -> {
                    val raw = snapshot.trimmedString(field.key)
                    if (raw.isNotEmpty() && !EMAIL_REGEX.matches(raw)) {
                        return FormValidationError(field.key, rule.messageAr, rule.messageEn)
                    }
                }
                is ValidationRule.CustomRule -> {
                    if (!rule.isValid(snapshot)) {
                        return FormValidationError(field.key, rule.messageAr, rule.messageEn)
                    }
                }
            }
        }
        return null
    }

    private fun isMissingValue(field: FormFieldSchema, snapshot: FormDataSnapshot): Boolean {
        return when (field.type) {
            FormFieldType.ATTACHMENT -> snapshot.attachmentsFor(field.key).isEmpty() && snapshot.trimmedString(field.key).isEmpty()
            FormFieldType.MULTI_SELECT_CHIPS -> snapshot.stringSet(field.key).isEmpty()
            FormFieldType.SWITCH -> false
            FormFieldType.DATE, FormFieldType.DATE_TIME -> (snapshot.longOrNull(field.key) ?: 0L) <= 0L
            else -> snapshot.trimmedString(field.key).isEmpty()
        }
    }
}
