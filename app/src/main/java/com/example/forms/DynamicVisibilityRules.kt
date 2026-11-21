package com.example.forms

import androidx.compose.ui.text.input.ImeAction

data class FocusChainLink(
    val imeAction: ImeAction,
    val nextFocusKey: String?
)

object DynamicVisibilityRules {

    fun evaluate(rule: FieldRule?, snapshot: FormDataSnapshot): Boolean {
        if (rule == null) return true
        return when (rule) {
            is FieldRule.Equals -> valuesMatch(snapshot.raw(rule.fieldKey), rule.expected)
            is FieldRule.NotEquals -> !valuesMatch(snapshot.raw(rule.fieldKey), rule.unexpected)
            is FieldRule.InValues -> {
                val actual = snapshot.string(rule.fieldKey)
                actual in rule.accepted
            }
            is FieldRule.IsTrue -> snapshot.boolean(rule.fieldKey, default = false)
            is FieldRule.IsFalse -> !snapshot.boolean(rule.fieldKey, default = false)
            is FieldRule.NotBlank -> snapshot.trimmedString(rule.fieldKey).isNotEmpty()
            is FieldRule.GreaterThanInt -> {
                val v = snapshot.intOrNull(rule.fieldKey) ?: return false
                v > rule.threshold
            }
            is FieldRule.GreaterThanDouble -> {
                val v = snapshot.doubleOrNull(rule.fieldKey) ?: return false
                v > rule.threshold
            }
            is FieldRule.Predicate -> rule.check(snapshot)
            is FieldRule.And -> rule.rules.all { evaluate(it, snapshot) }
            is FieldRule.Or -> rule.rules.any { evaluate(it, snapshot) }
            is FieldRule.Not -> !evaluate(rule.rule, snapshot)
        }
    }

    fun visibleSectionIds(schema: FormSchema, snapshot: FormDataSnapshot): Set<String> {
        return schema.sections
            .filter { evaluate(it.visibilityRule, snapshot) }
            .mapTo(LinkedHashSet()) { it.id }
    }

    fun visibleFields(schema: FormSchema, snapshot: FormDataSnapshot): List<FormFieldSchema> {
        val visibleSections = visibleSectionIds(schema, snapshot)
        return schema.fields.filter { field ->
            field.sectionId in visibleSections && evaluate(field.visibilityRule, snapshot)
        }
    }

    fun isFieldEnabled(field: FormFieldSchema, snapshot: FormDataSnapshot): Boolean {
        return !field.readOnly && evaluate(field.enabledRule, snapshot)
    }

    /**
     * Automatically builds sequential keyboard focus links across currently visible
     * focusable fields, so conditional hidden fields are skipped cleanly and the last
     * visible field always gets ImeAction.Done (unless explicitly overridden).
     */
    fun resolveFocusLinks(visibleFields: List<FormFieldSchema>): Map<String, FocusChainLink> {
        val focusables = visibleFields.filter { it.isKeyboardFocusableInput }
        if (focusables.isEmpty()) return emptyMap()
        val visibleFocusableKeys = focusables.mapTo(HashSet()) { it.key }
        val result = LinkedHashMap<String, FocusChainLink>(focusables.size)

        focusables.forEachIndexed { idx, field ->
            val explicitNext = field.nextFocusKey?.takeIf { it in visibleFocusableKeys }
            val defaultNext = focusables.getOrNull(idx + 1)?.key
            val resolvedNext = if (field.imeActionOverride == ImeAction.Done) {
                null
            } else {
                explicitNext ?: defaultNext
            }
            val resolvedAction = field.imeActionOverride ?: if (resolvedNext != null) {
                ImeAction.Next
            } else {
                ImeAction.Done
            }
            result[field.key] = FocusChainLink(
                imeAction = resolvedAction,
                nextFocusKey = if (resolvedAction == ImeAction.Next) resolvedNext else null
            )
        }
        return result
    }

    private fun valuesMatch(actual: Any?, expected: Any?): Boolean {
        if (actual == expected) return true
        if (actual == null || expected == null) return false
        val actualStr = if (actual is Enum<*>) actual.name else actual.toString()
        val expectedStr = if (expected is Enum<*>) expected.name else expected.toString()
        return actualStr == expectedStr
    }
}
