package com.example.forms

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.theme.SaudiRiyalFontSupport

enum class FormType(
    val titleAr: String,
    val titleEn: String
) {
    PROPERTY("العقار", "Property"),
    UNIT("الوحدة", "Unit"),
    TENANT("المستأجر والعقد", "Tenant & Lease"),
    PAYMENT("سند / دفعة", "Payment / Receipt"),
    EXPENSE("صيانة / مصروف", "Maintenance / Expense"),
    TASK("مهمة / موعد", "Task / Event"),
    MARKETING_OFFER("عرض تسويقي", "Marketing Offer"),
    MAINTENANCE_REQUEST("طلب صيانة", "Maintenance Request"),
    GENERIC("نموذج عام", "Generic Form")
}

enum class FormFieldType {
    TEXT,
    MULTILINE_TEXT,
    NUMBER,
    INTEGER,
    MONEY,
    PHONE,
    EMAIL,
    DATE,
    DATE_TIME,
    DROPDOWN,
    SINGLE_CHOICE_CHIPS,
    MULTI_SELECT_CHIPS,
    SWITCH,
    SMART_ENTITY,
    ATTACHMENT,
    INFO_BANNER,
    CUSTOM_CONTENT
}

data class FormOption(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val subtitleAr: String = "",
    val subtitleEn: String = "",
    val enabled: Boolean = true,
    val disabledReasonAr: String = "",
    val disabledReasonEn: String = ""
) {
    fun localizedLabel(lang: String): String = if (lang == "en") labelEn else labelAr
}

sealed interface FieldRule {
    data class Equals(val fieldKey: String, val expected: Any?) : FieldRule
    data class NotEquals(val fieldKey: String, val unexpected: Any?) : FieldRule
    data class InValues(val fieldKey: String, val accepted: Set<String>) : FieldRule
    data class IsTrue(val fieldKey: String) : FieldRule
    data class IsFalse(val fieldKey: String) : FieldRule
    data class NotBlank(val fieldKey: String) : FieldRule
    data class GreaterThanInt(val fieldKey: String, val threshold: Int) : FieldRule
    data class GreaterThanDouble(val fieldKey: String, val threshold: Double) : FieldRule
    data class Predicate(val check: (FormDataSnapshot) -> Boolean) : FieldRule
    data class And(val rules: List<FieldRule>) : FieldRule {
        constructor(vararg rules: FieldRule) : this(rules.toList())
    }
    data class Or(val rules: List<FieldRule>) : FieldRule {
        constructor(vararg rules: FieldRule) : this(rules.toList())
    }
    data class Not(val rule: FieldRule) : FieldRule
}

sealed interface ValidationRule {
    data class Required(
        val messageAr: String = "",
        val messageEn: String = ""
    ) : ValidationRule

    data class PositiveDouble(
        val messageAr: String = "يرجى إدخال مبلغ صحيح أكبر من صفر",
        val messageEn: String = "Please enter a valid amount greater than zero"
    ) : ValidationRule

    data class NonNegativeDouble(
        val messageAr: String = "يرجى إدخال قيمة رقمية صحيحة",
        val messageEn: String = "Please enter a valid non-negative number"
    ) : ValidationRule

    data class MinInt(
        val min: Int,
        val messageAr: String,
        val messageEn: String
    ) : ValidationRule

    data class MaxInt(
        val max: Int,
        val messageAr: String,
        val messageEn: String
    ) : ValidationRule

    data class PhoneFormat(
        val messageAr: String = "يرجى إدخال رقم هاتف صحيح",
        val messageEn: String = "Please enter a valid phone number"
    ) : ValidationRule

    data class EmailFormat(
        val messageAr: String = "يرجى إدخال بريد إلكتروني صحيح",
        val messageEn: String = "Please enter a valid email address"
    ) : ValidationRule

    data class CustomRule(
        val id: String,
        val messageAr: String,
        val messageEn: String,
        val isValid: (FormDataSnapshot) -> Boolean
    ) : ValidationRule
}

data class FormFieldSchema(
    val key: String,
    val type: FormFieldType,
    val labelAr: String,
    val labelEn: String,
    val placeholderAr: String = "",
    val placeholderEn: String = "",
    val helperTextAr: String = "",
    val helperTextEn: String = "",
    val required: Boolean = false,
    val sectionId: String = "default",
    val rowGroupId: String? = null,
    val rowWeight: Float = 1f,
    val testTag: String = "",
    val leadingIcon: ImageVector? = null,
    val imeActionOverride: ImeAction? = null,
    val nextFocusKey: String? = null,
    val skipAutoFocusChain: Boolean = false,
    val visibilityRule: FieldRule? = null,
    val enabledRule: FieldRule? = null,
    val validationRules: List<ValidationRule> = emptyList(),
    val options: List<FormOption> = emptyList(),
    val currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL,
    val singleLine: Boolean = true,
    val digitsOnly: Boolean = false,
    val readOnly: Boolean = false,
    val allowQuickAdd: Boolean = false,
    val quickAddLabelAr: String = "إضافة سريعة",
    val quickAddLabelEn: String = "Quick Add",
    val maxAttachments: Int = 5
) {
    fun label(lang: String): String = if (lang == "en") labelEn else labelAr
    fun placeholder(lang: String): String = if (lang == "en") placeholderEn else placeholderAr
    fun helperText(lang: String): String = if (lang == "en") helperTextEn else helperTextAr

    val isKeyboardFocusableInput: Boolean
        get() = !readOnly && !skipAutoFocusChain && type in FOCUSABLE_INPUT_TYPES

    companion object {
        private val FOCUSABLE_INPUT_TYPES = setOf(
            FormFieldType.TEXT,
            FormFieldType.MULTILINE_TEXT,
            FormFieldType.NUMBER,
            FormFieldType.INTEGER,
            FormFieldType.MONEY,
            FormFieldType.PHONE,
            FormFieldType.EMAIL
        )
    }
}

data class FormSectionSchema(
    val id: String,
    val titleAr: String = "",
    val titleEn: String = "",
    val subtitleAr: String = "",
    val subtitleEn: String = "",
    val visibilityRule: FieldRule? = null,
    val isGlassCard: Boolean = false,
    val isHighlightedAccent: Boolean = false
)

data class FormSchema(
    val id: String,
    val formType: FormType,
    val titleAr: String,
    val titleEn: String,
    val editTitleAr: String = titleAr,
    val editTitleEn: String = titleEn,
    val submitLabelAr: String,
    val submitLabelEn: String,
    val editSubmitLabelAr: String = submitLabelAr,
    val editSubmitLabelEn: String = submitLabelEn,
    val submitTestTag: String,
    val sections: List<FormSectionSchema> = listOf(FormSectionSchema(id = "default")),
    val fields: List<FormFieldSchema>
) {
    fun resolveTitle(isEdit: Boolean, lang: String): String =
        if (isEdit) (if (lang == "en") editTitleEn else editTitleAr)
        else (if (lang == "en") titleEn else titleAr)

    fun resolveSubmitLabel(isEdit: Boolean, lang: String): String =
        if (isEdit) (if (lang == "en") editSubmitLabelEn else editSubmitLabelAr)
        else (if (lang == "en") submitLabelEn else submitLabelAr)
}
