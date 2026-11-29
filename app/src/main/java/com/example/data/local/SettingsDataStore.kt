package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "emerald_estate_settings")

data class CurrencyOption(
    val code: String,
    val symbol: String,
    val arabicName: String,
    val altSymbols: List<String> = listOf(symbol)
)

data class CountryOption(
    val code: String,
    val arabicName: String,
    val defaultCurrencyCode: String
)

enum class AppLanguageOption(val code: String, val label: String) {
    ARABIC("ar", "العربية"),
    ENGLISH("en", "English");

    companion object {
        fun fromCode(code: String): AppLanguageOption = entries.find { it.code == code } ?: ARABIC
    }
}

enum class DateFormatOption(val key: String, val pattern: String, val exampleArabic: String) {
    YYYY_MM_DD("YYYY_MM_DD", "yyyy/MM/dd", "2026/11/18 (سنة/شهر/يوم)"),
    DD_MM_YYYY("DD_MM_YYYY", "dd/MM/yyyy", "18/11/2026 (يوم/شهر/سنة)"),
    DD_MMM_YYYY("DD_MMM_YYYY", "dd MMM yyyy", "18 نوفمبر 2026");

    companion object {
        fun fromKey(key: String): DateFormatOption = entries.find { it.key == key } ?: YYYY_MM_DD
    }
}

enum class NumberFormatOption(val key: String, val arabicLabel: String) {
    LATIN("LATIN", "أرقام إنجليزية (1,234.50)"),
    ARABIC_EASTERN("ARABIC_EASTERN", "أرقام عربية مشرقية (١٬٢٣٤٫٥٠)");

    companion object {
        fun fromKey(key: String): NumberFormatOption = entries.find { it.key == key } ?: LATIN
    }
}

enum class AppFontOption(val key: String, val arabicName: String, val description: String) {
    CAIRO("CAIRO", "القاهرة (Cairo)", "خط هندسي عصري واضح للعناوين والأرقام"),
    TAJAWAL("TAJAWAL", "تجول (Tajawal)", "خط سلس وأنيق للقراءة والبيانات"),
    ALMARAI("ALMARAI", "المراعي (Almarai)", "خط واجهات عالية الوضوح والترتيب"),
    READEX_PRO("READEX_PRO", "ريدكس برو (Readex Pro)", "خط حديث متوازن بين العربي والإنجليزي"),
    AMIRI("AMIRI", "أميري (Amiri)", "خط كلاسيكي مستوحى من خط النسخ للعقود"),
    SAUDI("SAUDI", "الخط السعودي (Saudi-Riyal)", "الخط السعودي الرسمي وخط رمز الريال السعودي الجديد (Saudi-Riyal)"),
    SYSTEM("SYSTEM", "خط النظام الافتراضي", "استخدام الخط الافتراضي للنظام"),
    CUSTOM("CUSTOM", "خط مخصص (ملف خارجي)", "استخدام ملف خط TTF / OTF مضاف من الجهاز");

    companion object {
        fun fromKey(key: String): AppFontOption = when (key) {
            "SAUDI_RIYAL" -> SAUDI
            else -> entries.find { it.key == key } ?: CAIRO
        }
    }
}

const val MIN_APP_FONT_SCALE = 0.85f
const val MAX_APP_FONT_SCALE = 1.30f
const val DEFAULT_APP_FONT_SCALE = 1.0f

fun normalizeAppFontScale(scale: Float): Float =
    scale.takeIf { !it.isNaN() && !it.isInfinite() }
        ?.coerceIn(MIN_APP_FONT_SCALE, MAX_APP_FONT_SCALE)
        ?: DEFAULT_APP_FONT_SCALE

enum class AppFontScaleOption(
    val scale: Float,
    val arabicLabel: String,
    val englishLabel: String
) {
    SMALL(0.88f, "صغير", "Small"),
    DEFAULT(1.00f, "افتراضي", "Default"),
    MEDIUM_LARGE(1.12f, "متوسط كبير", "Large"),
    EXTRA_LARGE(1.24f, "كبير جداً", "Extra Large");

    companion object {
        fun closestPreset(scale: Float): AppFontScaleOption =
            entries.minByOrNull { kotlin.math.abs(it.scale - scale) } ?: DEFAULT
    }
}

enum class DashboardQuickShortcut(
    val arabicTitle: String,
    val arabicSubtitle: String,
    val testTag: String
) {
    ADD_TENANT("إضافة مستأجر", "تسجيل عقد وجدولة", "dash_add_tenant"),
    ADD_PROPERTY("إضافة عقار", "مبنى أو وحدة جديدة", "dash_add_property"),
    ADD_PAYMENT("إصدار سند قبض", "تحصيل إيجار أو رسوم", "dash_add_receipt"),
    ADD_MAINTENANCE("بلاغ صيانة", "تسجيل عطل أو مصروف", "dash_add_maintenance"),
    ADD_TASK("إنشاء مهمة", "موعد أو تذكير بالتقويم", "dash_add_task"),
    ADD_LEAD("تسجيل مهتم", "عميل محتمل وتواصل", "dash_add_lead");

    companion object {
        val DEFAULT_SHORTCUTS: List<DashboardQuickShortcut> = listOf(
            ADD_TENANT,
            ADD_PAYMENT,
            ADD_MAINTENANCE,
            ADD_TASK
        )
        val DEFAULT_KEYS: List<String> = DEFAULT_SHORTCUTS.map { it.name }

        fun fromKey(key: String): DashboardQuickShortcut? = entries.find { it.name == key }

        fun normalize(keys: List<String>): List<DashboardQuickShortcut> {
            val valid = keys.mapNotNull { fromKey(it.trim()) }.distinct().take(4).toMutableList()
            for (fallback in DEFAULT_SHORTCUTS) {
                if (valid.size >= 4) break
                if (fallback !in valid) valid.add(fallback)
            }
            return valid
        }

        fun parseStored(joined: String?): List<String> {
            if (joined.isNullOrBlank()) return DEFAULT_KEYS
            val raw = joined.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            return normalize(raw).map { it.name }
        }
    }
}

val AvailableCurrencies = listOf(
    CurrencyOption("SAR", "ر.س", "ريال سعودي", listOf("\u20C1", "ر.س", "﷼")),
    CurrencyOption("AED", "د.إ", "درهم إماراتي", listOf("د.إ")),
    CurrencyOption("KWD", "د.ك", "دينار كويتي", listOf("د.ك")),
    CurrencyOption("QAR", "ر.ق", "ريال قطري", listOf("ر.ق")),
    CurrencyOption("OMR", "ر.ع", "ريال عماني", listOf("ر.ع")),
    CurrencyOption("BHD", "د.ب", "دينار بحريني", listOf("د.ب")),
    CurrencyOption("EGP", "ج.م", "جنيه مصري", listOf("ج.م")),
    CurrencyOption("JOD", "د.أ", "دينار أردني", listOf("د.أ")),
    CurrencyOption("USD", "$", "دولار أمريكي", listOf("$")),
    CurrencyOption("EUR", "€", "يورو", listOf("€")),
    CurrencyOption("GBP", "£", "جنيه إسترليني", listOf("£")),
    CurrencyOption("TRY", "₺", "ليرة تركية", listOf("₺"))
)

val AvailableCountries = listOf(
    CountryOption("SA", "المملكة العربية السعودية", "SAR"),
    CountryOption("AE", "الإمارات العربية المتحدة", "AED"),
    CountryOption("KW", "دولة الكويت", "KWD"),
    CountryOption("QA", "دولة قطر", "QAR"),
    CountryOption("OM", "سلطنة عمان", "OMR"),
    CountryOption("BH", "مملكة البحرين", "BHD"),
    CountryOption("EG", "جمهورية مصر العربية", "EGP"),
    CountryOption("JO", "المملكة الأردنية الهاشمية", "JOD"),
    CountryOption("OTHER", "دولة أخرى", "USD")
)

data class CompanySettings(
    val officeName: String = "Aqar Plus | عقار بلس",
    val ownerName: String = "",
    val companyPhone: String = "",
    val companyEmail: String = "",
    val companyAddress: String = "",
    val countryCode: String = "SA",
    val currencyCode: String = "SAR",
    val currencySymbol: String = "ر.س",
    val crNumber: String = "",
    val vatNumber: String = "",
    val taxRatePercent: Double = 0.0,
    val receiptFooterNote: String = "شكراً لتعاملكم معنا • هذا السند صادر إلكترونياً",
    val logoPath: String = "",
    val pinEnabled: Boolean = false,
    val pinCode: String = "",
    val hasCompletedOnboarding: Boolean = false,
    val themeKey: String = "EMERALD_ESTATE",
    val themeMode: String = "LIGHT",
    val useDynamicColor: Boolean = false,
    val languageCode: String = "ar",
    val dateFormatPattern: String = "YYYY_MM_DD",
    val numberFormatMode: String = "LATIN",
    val lastBackupMillis: Long = 0L,
    val leadRecipientPhone: String = "",
    val leadGroupLink: String = "",
    val receiptTemplateStyle: String = "MODERN_FINANCIAL",
    val receiptShowLogo: Boolean = true,
    val receiptShowTaxInfo: Boolean = true,
    val receiptShowTenantPhone: Boolean = true,
    val receiptShowUnitDetails: Boolean = true,
    val receiptShowNotes: Boolean = true,
    val reportShowSummaryCards: Boolean = true,
    val reportShowExpensesSection: Boolean = true,
    val reportShowContractsSection: Boolean = true,
    val appFontKey: String = "CAIRO",
    val customFontPath: String = "",
    val customFontName: String = "",
    val notificationsEnabled: Boolean = true,
    val notifyRentDue: Boolean = true,
    val notifyContractExpiry: Boolean = true,
    val notifyTasks: Boolean = true,
    val notifyMaintenance: Boolean = true,
    val rentReminderDaysBefore: Int = 3,
    val contractReminderDaysBefore: Int = 30,
    val reminderHourOfDay: Int = 9,
    val dashboardQuickShortcuts: List<String> = DashboardQuickShortcut.DEFAULT_KEYS,
    val fontScale: Float = DEFAULT_APP_FONT_SCALE,
    val receiptDocumentLanguage: String = "FOLLOW_APP",
    val receiptDateFormat: String = "FOLLOW_APP",
    val receiptNumberFormat: String = "FOLLOW_APP",
    val receiptCurrencyFormat: String = "SYMBOL",
    val receiptShowQrCode: Boolean = true,
    val receiptShowAmountInWords: Boolean = true,
    val receiptShowInstallmentNumber: Boolean = true,
    val receiptShowSignature: Boolean = true,
    val receiptShowPaymentMethod: Boolean = true,
    val receiptShowIssuedBy: Boolean = true,
    val receiptShowRemainingBalance: Boolean = true,
    val receiptShowVatBreakdown: Boolean = false,
    val receiptElementOrderJoined: String =
        "HEADER_BRANDING,AMOUNT_HIGHLIGHT,PARTIES_AND_PROPERTY,PAYMENT_BREAKDOWN,INSTALLMENT_AND_BALANCE,NOTES_AND_FOOTER,QR_AND_SIGNATURES",
    val receiptNumberPrefix: String = "REC",
    val receiptNumberPadding: Int = 4,
    val receiptNumberIncludeYear: Boolean = true,
    val receiptExportQuality: String = "HIGH",
    val receiptDefaultShareFormat: String = "PDF",
    val receiptDefaultShareTemplate: String = "FOLLOW_DEFAULT",
    val reportDefaultLanguage: String = "FOLLOW_APP",
    val autoOptimizeMediaOnImport: Boolean = true,
    val compressBeforeEncryptLocal: Boolean = false
) {
    companion object {
        const val DEFAULT_RECEIPT_ELEMENT_ORDER =
            "HEADER_BRANDING,AMOUNT_HIGHLIGHT,PARTIES_AND_PROPERTY,PAYMENT_BREAKDOWN,INSTALLMENT_AND_BALANCE,NOTES_AND_FOOTER,QR_AND_SIGNATURES"
    }
}

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val OFFICE_NAME = stringPreferencesKey("office_name")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val COMPANY_PHONE = stringPreferencesKey("company_phone")
        val COMPANY_EMAIL = stringPreferencesKey("company_email")
        val COMPANY_ADDRESS = stringPreferencesKey("company_address")
        val COUNTRY_CODE = stringPreferencesKey("country_code")
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val CR_NUMBER = stringPreferencesKey("cr_number")
        val VAT_NUMBER = stringPreferencesKey("vat_number")
        val TAX_RATE_PERCENT = doublePreferencesKey("tax_rate_percent")
        val RECEIPT_FOOTER_NOTE = stringPreferencesKey("receipt_footer_note")
        val LOGO_PATH = stringPreferencesKey("logo_path")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_CODE = stringPreferencesKey("pin_code")
        val ONBOARDED = booleanPreferencesKey("has_completed_onboarding")
        val THEME_KEY = stringPreferencesKey("app_theme_key")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val DATE_FORMAT = stringPreferencesKey("date_format_pattern")
        val NUMBER_FORMAT = stringPreferencesKey("number_format_mode")
        val LAST_BACKUP_MILLIS = longPreferencesKey("last_backup_millis")
        val LEAD_RECIPIENT_PHONE = stringPreferencesKey("lead_recipient_phone")
        val LEAD_GROUP_LINK = stringPreferencesKey("lead_group_link")
        val RECEIPT_TEMPLATE_STYLE = stringPreferencesKey("receipt_template_style")
        val RECEIPT_SHOW_LOGO = booleanPreferencesKey("receipt_show_logo")
        val RECEIPT_SHOW_TAX_INFO = booleanPreferencesKey("receipt_show_tax_info")
        val RECEIPT_SHOW_TENANT_PHONE = booleanPreferencesKey("receipt_show_tenant_phone")
        val RECEIPT_SHOW_UNIT_DETAILS = booleanPreferencesKey("receipt_show_unit_details")
        val RECEIPT_SHOW_NOTES = booleanPreferencesKey("receipt_show_notes")
        val REPORT_SHOW_SUMMARY_CARDS = booleanPreferencesKey("report_show_summary_cards")
        val REPORT_SHOW_EXPENSES_SECTION = booleanPreferencesKey("report_show_expenses_section")
        val REPORT_SHOW_CONTRACTS_SECTION = booleanPreferencesKey("report_show_contracts_section")
        val APP_FONT_KEY = stringPreferencesKey("app_font_key")
        val CUSTOM_FONT_PATH = stringPreferencesKey("custom_font_path")
        val CUSTOM_FONT_NAME = stringPreferencesKey("custom_font_name")
        val APP_FONT_SCALE = floatPreferencesKey("app_font_scale")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_RENT_DUE = booleanPreferencesKey("notify_rent_due")
        val NOTIFY_CONTRACT_EXPIRY = booleanPreferencesKey("notify_contract_expiry")
        val NOTIFY_TASKS = booleanPreferencesKey("notify_tasks")
        val NOTIFY_MAINTENANCE = booleanPreferencesKey("notify_maintenance")
        val RENT_REMINDER_DAYS_BEFORE = intPreferencesKey("rent_reminder_days_before")
        val CONTRACT_REMINDER_DAYS_BEFORE = intPreferencesKey("contract_reminder_days_before")
        val REMINDER_HOUR_OF_DAY = intPreferencesKey("reminder_hour_of_day")
        val DASHBOARD_QUICK_SHORTCUTS = stringPreferencesKey("dashboard_quick_shortcuts")
        val RECEIPT_DOC_LANGUAGE = stringPreferencesKey("receipt_document_language")
        val RECEIPT_DATE_FORMAT = stringPreferencesKey("receipt_date_format")
        val RECEIPT_NUMBER_FORMAT = stringPreferencesKey("receipt_number_format")
        val RECEIPT_CURRENCY_FORMAT = stringPreferencesKey("receipt_currency_format")
        val RECEIPT_SHOW_QR = booleanPreferencesKey("receipt_show_qr_code")
        val RECEIPT_SHOW_AMOUNT_WORDS = booleanPreferencesKey("receipt_show_amount_in_words")
        val RECEIPT_SHOW_INSTALLMENT_NO = booleanPreferencesKey("receipt_show_installment_number")
        val RECEIPT_SHOW_SIGNATURE = booleanPreferencesKey("receipt_show_signature")
        val RECEIPT_SHOW_PAYMENT_METHOD = booleanPreferencesKey("receipt_show_payment_method")
        val RECEIPT_SHOW_ISSUED_BY = booleanPreferencesKey("receipt_show_issued_by")
        val RECEIPT_SHOW_REMAINING_BAL = booleanPreferencesKey("receipt_show_remaining_balance")
        val RECEIPT_SHOW_VAT_BREAKDOWN = booleanPreferencesKey("receipt_show_vat_breakdown")
        val RECEIPT_ELEMENT_ORDER = stringPreferencesKey("receipt_element_order_joined")
        val RECEIPT_NUMBER_PREFIX = stringPreferencesKey("receipt_number_prefix")
        val RECEIPT_NUMBER_PADDING = intPreferencesKey("receipt_number_padding")
        val RECEIPT_NUMBER_INCLUDE_YEAR = booleanPreferencesKey("receipt_number_include_year")
        val RECEIPT_EXPORT_QUALITY = stringPreferencesKey("receipt_export_quality")
        val RECEIPT_DEFAULT_SHARE_FORMAT = stringPreferencesKey("receipt_default_share_format")
        val RECEIPT_DEFAULT_SHARE_TEMPLATE = stringPreferencesKey("receipt_default_share_template")
        val REPORT_DEFAULT_LANGUAGE = stringPreferencesKey("report_default_language")
        val AUTO_OPTIMIZE_MEDIA = booleanPreferencesKey("auto_optimize_media_on_import")
        val COMPRESS_BEFORE_ENCRYPT_LOCAL = booleanPreferencesKey("compress_before_encrypt_local")
    }

    val settingsFlow: Flow<CompanySettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
        val rawThemeKey = prefs[Keys.THEME_KEY] ?: "EMERALD_ESTATE"
        val defaultMode = if (rawThemeKey == "EMERALD_NIGHT" || rawThemeKey == "OBSIDIAN_GOLD") "DARK" else "LIGHT"
        CompanySettings(
            officeName = prefs[Keys.OFFICE_NAME] ?: "Aqar Plus | عقار بلس",
            ownerName = prefs[Keys.OWNER_NAME] ?: "",
            companyPhone = prefs[Keys.COMPANY_PHONE] ?: "",
            companyEmail = prefs[Keys.COMPANY_EMAIL] ?: "",
            companyAddress = prefs[Keys.COMPANY_ADDRESS] ?: "",
            countryCode = prefs[Keys.COUNTRY_CODE] ?: "SA",
            currencyCode = prefs[Keys.CURRENCY_CODE] ?: "SAR",
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "ر.س",
            crNumber = prefs[Keys.CR_NUMBER] ?: "",
            vatNumber = prefs[Keys.VAT_NUMBER] ?: "",
            taxRatePercent = prefs[Keys.TAX_RATE_PERCENT] ?: 0.0,
            receiptFooterNote = prefs[Keys.RECEIPT_FOOTER_NOTE]
                ?: "شكراً لتعاملكم معنا • هذا السند صادر إلكترونياً",
            logoPath = prefs[Keys.LOGO_PATH] ?: "",
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            pinCode = prefs[Keys.PIN_CODE] ?: "",
            hasCompletedOnboarding = prefs[Keys.ONBOARDED] ?: false,
            themeKey = rawThemeKey,
            themeMode = prefs[Keys.THEME_MODE] ?: defaultMode,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "ar",
            dateFormatPattern = prefs[Keys.DATE_FORMAT] ?: "YYYY_MM_DD",
            numberFormatMode = prefs[Keys.NUMBER_FORMAT] ?: "LATIN",
            lastBackupMillis = prefs[Keys.LAST_BACKUP_MILLIS] ?: 0L,
            leadRecipientPhone = prefs[Keys.LEAD_RECIPIENT_PHONE] ?: "",
            leadGroupLink = prefs[Keys.LEAD_GROUP_LINK] ?: "",
            receiptTemplateStyle = prefs[Keys.RECEIPT_TEMPLATE_STYLE] ?: "MODERN_FINANCIAL",
            receiptShowLogo = prefs[Keys.RECEIPT_SHOW_LOGO] ?: true,
            receiptShowTaxInfo = prefs[Keys.RECEIPT_SHOW_TAX_INFO] ?: true,
            receiptShowTenantPhone = prefs[Keys.RECEIPT_SHOW_TENANT_PHONE] ?: true,
            receiptShowUnitDetails = prefs[Keys.RECEIPT_SHOW_UNIT_DETAILS] ?: true,
            receiptShowNotes = prefs[Keys.RECEIPT_SHOW_NOTES] ?: true,
            reportShowSummaryCards = prefs[Keys.REPORT_SHOW_SUMMARY_CARDS] ?: true,
            reportShowExpensesSection = prefs[Keys.REPORT_SHOW_EXPENSES_SECTION] ?: true,
            reportShowContractsSection = prefs[Keys.REPORT_SHOW_CONTRACTS_SECTION] ?: true,
            appFontKey = prefs[Keys.APP_FONT_KEY] ?: "CAIRO",
            customFontPath = prefs[Keys.CUSTOM_FONT_PATH] ?: "",
            customFontName = prefs[Keys.CUSTOM_FONT_NAME] ?: "",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notifyRentDue = prefs[Keys.NOTIFY_RENT_DUE] ?: true,
            notifyContractExpiry = prefs[Keys.NOTIFY_CONTRACT_EXPIRY] ?: true,
            notifyTasks = prefs[Keys.NOTIFY_TASKS] ?: true,
            notifyMaintenance = prefs[Keys.NOTIFY_MAINTENANCE] ?: true,
            rentReminderDaysBefore = (prefs[Keys.RENT_REMINDER_DAYS_BEFORE] ?: 3).coerceIn(0, 14),
            contractReminderDaysBefore = (prefs[Keys.CONTRACT_REMINDER_DAYS_BEFORE] ?: 30).coerceIn(1, 90),
            reminderHourOfDay = (prefs[Keys.REMINDER_HOUR_OF_DAY] ?: 9).coerceIn(0, 23),
            dashboardQuickShortcuts = DashboardQuickShortcut.parseStored(prefs[Keys.DASHBOARD_QUICK_SHORTCUTS]),
            fontScale = normalizeAppFontScale(prefs[Keys.APP_FONT_SCALE] ?: DEFAULT_APP_FONT_SCALE),
            receiptDocumentLanguage = prefs[Keys.RECEIPT_DOC_LANGUAGE] ?: "FOLLOW_APP",
            receiptDateFormat = prefs[Keys.RECEIPT_DATE_FORMAT] ?: "FOLLOW_APP",
            receiptNumberFormat = prefs[Keys.RECEIPT_NUMBER_FORMAT] ?: "FOLLOW_APP",
            receiptCurrencyFormat = prefs[Keys.RECEIPT_CURRENCY_FORMAT] ?: "SYMBOL",
            receiptShowQrCode = prefs[Keys.RECEIPT_SHOW_QR] ?: true,
            receiptShowAmountInWords = prefs[Keys.RECEIPT_SHOW_AMOUNT_WORDS] ?: true,
            receiptShowInstallmentNumber = prefs[Keys.RECEIPT_SHOW_INSTALLMENT_NO] ?: true,
            receiptShowSignature = prefs[Keys.RECEIPT_SHOW_SIGNATURE] ?: true,
            receiptShowPaymentMethod = prefs[Keys.RECEIPT_SHOW_PAYMENT_METHOD] ?: true,
            receiptShowIssuedBy = prefs[Keys.RECEIPT_SHOW_ISSUED_BY] ?: true,
            receiptShowRemainingBalance = prefs[Keys.RECEIPT_SHOW_REMAINING_BAL] ?: true,
            receiptShowVatBreakdown = prefs[Keys.RECEIPT_SHOW_VAT_BREAKDOWN] ?: false,
            receiptElementOrderJoined = prefs[Keys.RECEIPT_ELEMENT_ORDER] ?: CompanySettings.DEFAULT_RECEIPT_ELEMENT_ORDER,
            receiptNumberPrefix = prefs[Keys.RECEIPT_NUMBER_PREFIX] ?: "REC",
            receiptNumberPadding = (prefs[Keys.RECEIPT_NUMBER_PADDING] ?: 4).coerceIn(2, 8),
            receiptNumberIncludeYear = prefs[Keys.RECEIPT_NUMBER_INCLUDE_YEAR] ?: true,
            receiptExportQuality = prefs[Keys.RECEIPT_EXPORT_QUALITY] ?: "HIGH",
            receiptDefaultShareFormat = prefs[Keys.RECEIPT_DEFAULT_SHARE_FORMAT] ?: "PDF",
            receiptDefaultShareTemplate = prefs[Keys.RECEIPT_DEFAULT_SHARE_TEMPLATE] ?: "FOLLOW_DEFAULT",
            reportDefaultLanguage = prefs[Keys.REPORT_DEFAULT_LANGUAGE] ?: "FOLLOW_APP",
            autoOptimizeMediaOnImport = prefs[Keys.AUTO_OPTIMIZE_MEDIA] ?: true,
            compressBeforeEncryptLocal = prefs[Keys.COMPRESS_BEFORE_ENCRYPT_LOCAL] ?: false
        )
    }

    suspend fun updateCompanyInfo(
        officeName: String,
        ownerName: String,
        companyPhone: String,
        companyEmail: String,
        companyAddress: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String,
        crNumber: String,
        vatNumber: String,
        taxRatePercent: Double,
        receiptFooterNote: String
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.OFFICE_NAME] = officeName.trim()
            prefs[Keys.OWNER_NAME] = ownerName.trim()
            prefs[Keys.COMPANY_PHONE] = companyPhone.trim()
            prefs[Keys.COMPANY_EMAIL] = companyEmail.trim()
            prefs[Keys.COMPANY_ADDRESS] = companyAddress.trim()
            prefs[Keys.COUNTRY_CODE] = countryCode
            prefs[Keys.CURRENCY_CODE] = currencyCode
            prefs[Keys.CURRENCY_SYMBOL] = currencySymbol
            prefs[Keys.CR_NUMBER] = crNumber.trim()
            prefs[Keys.VAT_NUMBER] = vatNumber.trim()
            prefs[Keys.TAX_RATE_PERCENT] = taxRatePercent
            prefs[Keys.RECEIPT_FOOTER_NOTE] = receiptFooterNote.trim()
        }
    }

    suspend fun updateAppPreferences(
        languageCode: String,
        dateFormatPattern: String,
        numberFormatMode: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = languageCode
            prefs[Keys.DATE_FORMAT] = dateFormatPattern
            prefs[Keys.NUMBER_FORMAT] = numberFormatMode
            prefs[Keys.COUNTRY_CODE] = countryCode
            prefs[Keys.CURRENCY_CODE] = currencyCode
            prefs[Keys.CURRENCY_SYMBOL] = currencySymbol
        }
    }

    suspend fun updateLeadRoutingSettings(
        recipientPhone: String,
        groupLink: String
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LEAD_RECIPIENT_PHONE] = recipientPhone.trim()
            prefs[Keys.LEAD_GROUP_LINK] = groupLink.trim()
        }
    }

    suspend fun updateLogoPath(path: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LOGO_PATH] = path
        }
    }

    suspend fun updatePinSecurity(enabled: Boolean, pinCode: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PIN_ENABLED] = enabled
            prefs[Keys.PIN_CODE] = pinCode
        }
    }

    suspend fun updateTheme(themeKey: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_KEY] = themeKey
        }
    }

    suspend fun updateThemeMode(themeMode: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode
        }
    }

    suspend fun updateUseDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.USE_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun updateLastBackupMillis(millis: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_MILLIS] = millis
        }
    }

    suspend fun restoreFromBackup(settings: CompanySettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.OFFICE_NAME] = settings.officeName
            prefs[Keys.OWNER_NAME] = settings.ownerName
            prefs[Keys.COMPANY_PHONE] = settings.companyPhone
            prefs[Keys.COMPANY_EMAIL] = settings.companyEmail
            prefs[Keys.COMPANY_ADDRESS] = settings.companyAddress
            prefs[Keys.COUNTRY_CODE] = settings.countryCode
            prefs[Keys.CURRENCY_CODE] = settings.currencyCode
            prefs[Keys.CURRENCY_SYMBOL] = settings.currencySymbol
            prefs[Keys.CR_NUMBER] = settings.crNumber
            prefs[Keys.VAT_NUMBER] = settings.vatNumber
            prefs[Keys.TAX_RATE_PERCENT] = settings.taxRatePercent
            prefs[Keys.RECEIPT_FOOTER_NOTE] = settings.receiptFooterNote
            prefs[Keys.THEME_KEY] = settings.themeKey
            prefs[Keys.THEME_MODE] = settings.themeMode
            prefs[Keys.USE_DYNAMIC_COLOR] = settings.useDynamicColor
            prefs[Keys.LANGUAGE_CODE] = settings.languageCode
            prefs[Keys.DATE_FORMAT] = settings.dateFormatPattern
            prefs[Keys.NUMBER_FORMAT] = settings.numberFormatMode
            prefs[Keys.LEAD_RECIPIENT_PHONE] = settings.leadRecipientPhone
            prefs[Keys.LEAD_GROUP_LINK] = settings.leadGroupLink
            prefs[Keys.RECEIPT_TEMPLATE_STYLE] = settings.receiptTemplateStyle
            prefs[Keys.RECEIPT_SHOW_LOGO] = settings.receiptShowLogo
            prefs[Keys.RECEIPT_SHOW_TAX_INFO] = settings.receiptShowTaxInfo
            prefs[Keys.RECEIPT_SHOW_TENANT_PHONE] = settings.receiptShowTenantPhone
            prefs[Keys.RECEIPT_SHOW_UNIT_DETAILS] = settings.receiptShowUnitDetails
            prefs[Keys.RECEIPT_SHOW_NOTES] = settings.receiptShowNotes
            prefs[Keys.REPORT_SHOW_SUMMARY_CARDS] = settings.reportShowSummaryCards
            prefs[Keys.REPORT_SHOW_EXPENSES_SECTION] = settings.reportShowExpensesSection
            prefs[Keys.REPORT_SHOW_CONTRACTS_SECTION] = settings.reportShowContractsSection
            prefs[Keys.APP_FONT_KEY] = settings.appFontKey
            prefs[Keys.APP_FONT_SCALE] = normalizeAppFontScale(settings.fontScale)
            prefs[Keys.LOGO_PATH] = settings.logoPath
            prefs[Keys.CUSTOM_FONT_PATH] = settings.customFontPath
            prefs[Keys.CUSTOM_FONT_NAME] = settings.customFontName
            prefs[Keys.NOTIFICATIONS_ENABLED] = settings.notificationsEnabled
            prefs[Keys.NOTIFY_RENT_DUE] = settings.notifyRentDue
            prefs[Keys.NOTIFY_CONTRACT_EXPIRY] = settings.notifyContractExpiry
            prefs[Keys.NOTIFY_TASKS] = settings.notifyTasks
            prefs[Keys.NOTIFY_MAINTENANCE] = settings.notifyMaintenance
            prefs[Keys.RENT_REMINDER_DAYS_BEFORE] = settings.rentReminderDaysBefore
            prefs[Keys.CONTRACT_REMINDER_DAYS_BEFORE] = settings.contractReminderDaysBefore
            prefs[Keys.REMINDER_HOUR_OF_DAY] = settings.reminderHourOfDay
            prefs[Keys.DASHBOARD_QUICK_SHORTCUTS] = DashboardQuickShortcut.normalize(settings.dashboardQuickShortcuts)
                .joinToString(",") { it.name }
            prefs[Keys.RECEIPT_DOC_LANGUAGE] = settings.receiptDocumentLanguage
            prefs[Keys.RECEIPT_DATE_FORMAT] = settings.receiptDateFormat
            prefs[Keys.RECEIPT_NUMBER_FORMAT] = settings.receiptNumberFormat
            prefs[Keys.RECEIPT_CURRENCY_FORMAT] = settings.receiptCurrencyFormat
            prefs[Keys.RECEIPT_SHOW_QR] = settings.receiptShowQrCode
            prefs[Keys.RECEIPT_SHOW_AMOUNT_WORDS] = settings.receiptShowAmountInWords
            prefs[Keys.RECEIPT_SHOW_INSTALLMENT_NO] = settings.receiptShowInstallmentNumber
            prefs[Keys.RECEIPT_SHOW_SIGNATURE] = settings.receiptShowSignature
            prefs[Keys.RECEIPT_SHOW_PAYMENT_METHOD] = settings.receiptShowPaymentMethod
            prefs[Keys.RECEIPT_SHOW_ISSUED_BY] = settings.receiptShowIssuedBy
            prefs[Keys.RECEIPT_SHOW_REMAINING_BAL] = settings.receiptShowRemainingBalance
            prefs[Keys.RECEIPT_SHOW_VAT_BREAKDOWN] = settings.receiptShowVatBreakdown
            prefs[Keys.RECEIPT_ELEMENT_ORDER] = settings.receiptElementOrderJoined
            prefs[Keys.RECEIPT_NUMBER_PREFIX] = settings.receiptNumberPrefix
            prefs[Keys.RECEIPT_NUMBER_PADDING] = settings.receiptNumberPadding.coerceIn(2, 8)
            prefs[Keys.RECEIPT_NUMBER_INCLUDE_YEAR] = settings.receiptNumberIncludeYear
            prefs[Keys.RECEIPT_EXPORT_QUALITY] = settings.receiptExportQuality
            prefs[Keys.RECEIPT_DEFAULT_SHARE_FORMAT] = settings.receiptDefaultShareFormat
            prefs[Keys.RECEIPT_DEFAULT_SHARE_TEMPLATE] = settings.receiptDefaultShareTemplate
            prefs[Keys.REPORT_DEFAULT_LANGUAGE] = settings.reportDefaultLanguage
            prefs[Keys.AUTO_OPTIMIZE_MEDIA] = settings.autoOptimizeMediaOnImport
            prefs[Keys.COMPRESS_BEFORE_ENCRYPT_LOCAL] = settings.compressBeforeEncryptLocal
        }
    }

    suspend fun updateDashboardQuickShortcuts(shortcutKeys: List<String>) {
        val normalized = DashboardQuickShortcut.normalize(shortcutKeys).joinToString(",") { it.name }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DASHBOARD_QUICK_SHORTCUTS] = normalized
        }
    }

    suspend fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        notifyRentDue: Boolean,
        notifyContractExpiry: Boolean,
        notifyTasks: Boolean,
        notifyMaintenance: Boolean,
        rentReminderDaysBefore: Int,
        contractReminderDaysBefore: Int,
        reminderHourOfDay: Int
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = notificationsEnabled
            prefs[Keys.NOTIFY_RENT_DUE] = notifyRentDue
            prefs[Keys.NOTIFY_CONTRACT_EXPIRY] = notifyContractExpiry
            prefs[Keys.NOTIFY_TASKS] = notifyTasks
            prefs[Keys.NOTIFY_MAINTENANCE] = notifyMaintenance
            prefs[Keys.RENT_REMINDER_DAYS_BEFORE] = rentReminderDaysBefore.coerceIn(0, 14)
            prefs[Keys.CONTRACT_REMINDER_DAYS_BEFORE] = contractReminderDaysBefore.coerceIn(1, 90)
            prefs[Keys.REMINDER_HOUR_OF_DAY] = reminderHourOfDay.coerceIn(0, 23)
        }
    }

    suspend fun updateFontPreference(
        appFontKey: String,
        customFontPath: String? = null,
        customFontName: String? = null
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.APP_FONT_KEY] = appFontKey
            if (customFontPath != null) prefs[Keys.CUSTOM_FONT_PATH] = customFontPath
            if (customFontName != null) prefs[Keys.CUSTOM_FONT_NAME] = customFontName
        }
    }

    suspend fun updateFontScale(fontScale: Float) {
        val normalized = normalizeAppFontScale(fontScale)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.APP_FONT_SCALE] = normalized
        }
    }

    suspend fun updateReceiptAndReportPreferences(
        receiptTemplateStyle: String,
        receiptShowLogo: Boolean,
        receiptShowTaxInfo: Boolean,
        receiptShowTenantPhone: Boolean,
        receiptShowUnitDetails: Boolean,
        receiptShowNotes: Boolean,
        reportShowSummaryCards: Boolean,
        reportShowExpensesSection: Boolean,
        reportShowContractsSection: Boolean
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.RECEIPT_TEMPLATE_STYLE] = receiptTemplateStyle
            prefs[Keys.RECEIPT_SHOW_LOGO] = receiptShowLogo
            prefs[Keys.RECEIPT_SHOW_TAX_INFO] = receiptShowTaxInfo
            prefs[Keys.RECEIPT_SHOW_TENANT_PHONE] = receiptShowTenantPhone
            prefs[Keys.RECEIPT_SHOW_UNIT_DETAILS] = receiptShowUnitDetails
            prefs[Keys.RECEIPT_SHOW_NOTES] = receiptShowNotes
            prefs[Keys.REPORT_SHOW_SUMMARY_CARDS] = reportShowSummaryCards
            prefs[Keys.REPORT_SHOW_EXPENSES_SECTION] = reportShowExpensesSection
            prefs[Keys.REPORT_SHOW_CONTRACTS_SECTION] = reportShowContractsSection
        }
    }

    suspend fun saveFullReceiptCustomization(settings: CompanySettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.RECEIPT_TEMPLATE_STYLE] = settings.receiptTemplateStyle
            prefs[Keys.RECEIPT_SHOW_LOGO] = settings.receiptShowLogo
            prefs[Keys.RECEIPT_SHOW_TAX_INFO] = settings.receiptShowTaxInfo
            prefs[Keys.RECEIPT_SHOW_TENANT_PHONE] = settings.receiptShowTenantPhone
            prefs[Keys.RECEIPT_SHOW_UNIT_DETAILS] = settings.receiptShowUnitDetails
            prefs[Keys.RECEIPT_SHOW_NOTES] = settings.receiptShowNotes
            prefs[Keys.RECEIPT_FOOTER_NOTE] = settings.receiptFooterNote.trim()
            prefs[Keys.REPORT_SHOW_SUMMARY_CARDS] = settings.reportShowSummaryCards
            prefs[Keys.REPORT_SHOW_EXPENSES_SECTION] = settings.reportShowExpensesSection
            prefs[Keys.REPORT_SHOW_CONTRACTS_SECTION] = settings.reportShowContractsSection
            prefs[Keys.RECEIPT_DOC_LANGUAGE] = settings.receiptDocumentLanguage
            prefs[Keys.RECEIPT_DATE_FORMAT] = settings.receiptDateFormat
            prefs[Keys.RECEIPT_NUMBER_FORMAT] = settings.receiptNumberFormat
            prefs[Keys.RECEIPT_CURRENCY_FORMAT] = settings.receiptCurrencyFormat
            prefs[Keys.RECEIPT_SHOW_QR] = settings.receiptShowQrCode
            prefs[Keys.RECEIPT_SHOW_AMOUNT_WORDS] = settings.receiptShowAmountInWords
            prefs[Keys.RECEIPT_SHOW_INSTALLMENT_NO] = settings.receiptShowInstallmentNumber
            prefs[Keys.RECEIPT_SHOW_SIGNATURE] = settings.receiptShowSignature
            prefs[Keys.RECEIPT_SHOW_PAYMENT_METHOD] = settings.receiptShowPaymentMethod
            prefs[Keys.RECEIPT_SHOW_ISSUED_BY] = settings.receiptShowIssuedBy
            prefs[Keys.RECEIPT_SHOW_REMAINING_BAL] = settings.receiptShowRemainingBalance
            prefs[Keys.RECEIPT_SHOW_VAT_BREAKDOWN] = settings.receiptShowVatBreakdown
            prefs[Keys.RECEIPT_ELEMENT_ORDER] = settings.receiptElementOrderJoined
            prefs[Keys.RECEIPT_NUMBER_PREFIX] = settings.receiptNumberPrefix.trim().ifBlank { "REC" }
            prefs[Keys.RECEIPT_NUMBER_PADDING] = settings.receiptNumberPadding.coerceIn(2, 8)
            prefs[Keys.RECEIPT_NUMBER_INCLUDE_YEAR] = settings.receiptNumberIncludeYear
            prefs[Keys.RECEIPT_EXPORT_QUALITY] = settings.receiptExportQuality
            prefs[Keys.RECEIPT_DEFAULT_SHARE_FORMAT] = settings.receiptDefaultShareFormat
            prefs[Keys.RECEIPT_DEFAULT_SHARE_TEMPLATE] = settings.receiptDefaultShareTemplate
            prefs[Keys.REPORT_DEFAULT_LANGUAGE] = settings.reportDefaultLanguage
            prefs[Keys.AUTO_OPTIMIZE_MEDIA] = settings.autoOptimizeMediaOnImport
            prefs[Keys.COMPRESS_BEFORE_ENCRYPT_LOCAL] = settings.compressBeforeEncryptLocal
        }
    }

    suspend fun updateStorageOptimizationPrefs(
        autoOptimizeMediaOnImport: Boolean,
        compressBeforeEncryptLocal: Boolean
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_OPTIMIZE_MEDIA] = autoOptimizeMediaOnImport
            prefs[Keys.COMPRESS_BEFORE_ENCRYPT_LOCAL] = compressBeforeEncryptLocal
        }
    }

    suspend fun restoreDefaultReceiptSettings() {
        val defaults = CompanySettings()
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.RECEIPT_TEMPLATE_STYLE] = "MODERN_FINANCIAL"
            prefs[Keys.RECEIPT_SHOW_LOGO] = defaults.receiptShowLogo
            prefs[Keys.RECEIPT_SHOW_TAX_INFO] = defaults.receiptShowTaxInfo
            prefs[Keys.RECEIPT_SHOW_TENANT_PHONE] = defaults.receiptShowTenantPhone
            prefs[Keys.RECEIPT_SHOW_UNIT_DETAILS] = defaults.receiptShowUnitDetails
            prefs[Keys.RECEIPT_SHOW_NOTES] = defaults.receiptShowNotes
            prefs[Keys.RECEIPT_FOOTER_NOTE] = defaults.receiptFooterNote
            prefs[Keys.REPORT_SHOW_SUMMARY_CARDS] = defaults.reportShowSummaryCards
            prefs[Keys.REPORT_SHOW_EXPENSES_SECTION] = defaults.reportShowExpensesSection
            prefs[Keys.REPORT_SHOW_CONTRACTS_SECTION] = defaults.reportShowContractsSection
            prefs[Keys.RECEIPT_DOC_LANGUAGE] = defaults.receiptDocumentLanguage
            prefs[Keys.RECEIPT_DATE_FORMAT] = defaults.receiptDateFormat
            prefs[Keys.RECEIPT_NUMBER_FORMAT] = defaults.receiptNumberFormat
            prefs[Keys.RECEIPT_CURRENCY_FORMAT] = defaults.receiptCurrencyFormat
            prefs[Keys.RECEIPT_SHOW_QR] = defaults.receiptShowQrCode
            prefs[Keys.RECEIPT_SHOW_AMOUNT_WORDS] = defaults.receiptShowAmountInWords
            prefs[Keys.RECEIPT_SHOW_INSTALLMENT_NO] = defaults.receiptShowInstallmentNumber
            prefs[Keys.RECEIPT_SHOW_SIGNATURE] = defaults.receiptShowSignature
            prefs[Keys.RECEIPT_SHOW_PAYMENT_METHOD] = defaults.receiptShowPaymentMethod
            prefs[Keys.RECEIPT_SHOW_ISSUED_BY] = defaults.receiptShowIssuedBy
            prefs[Keys.RECEIPT_SHOW_REMAINING_BAL] = defaults.receiptShowRemainingBalance
            prefs[Keys.RECEIPT_SHOW_VAT_BREAKDOWN] = defaults.receiptShowVatBreakdown
            prefs[Keys.RECEIPT_ELEMENT_ORDER] = CompanySettings.DEFAULT_RECEIPT_ELEMENT_ORDER
            prefs[Keys.RECEIPT_NUMBER_PREFIX] = defaults.receiptNumberPrefix
            prefs[Keys.RECEIPT_NUMBER_PADDING] = defaults.receiptNumberPadding
            prefs[Keys.RECEIPT_NUMBER_INCLUDE_YEAR] = defaults.receiptNumberIncludeYear
            prefs[Keys.RECEIPT_EXPORT_QUALITY] = defaults.receiptExportQuality
            prefs[Keys.RECEIPT_DEFAULT_SHARE_FORMAT] = defaults.receiptDefaultShareFormat
            prefs[Keys.RECEIPT_DEFAULT_SHARE_TEMPLATE] = defaults.receiptDefaultShareTemplate
            prefs[Keys.REPORT_DEFAULT_LANGUAGE] = defaults.reportDefaultLanguage
        }
    }

    suspend fun updateOwnerName(ownerName: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.OWNER_NAME] = ownerName.trim()
        }
    }

    suspend fun clearAllSettings() {
        context.settingsDataStore.edit { prefs ->
            prefs.clear()
        }
    }

    suspend fun completeOnboarding(
        ownerName: String,
        officeName: String,
        pinEnabled: Boolean,
        pinCode: String
    ) {
        context.settingsDataStore.edit { prefs ->
            if (ownerName.isNotBlank()) prefs[Keys.OWNER_NAME] = ownerName.trim()
            if (officeName.isNotBlank()) prefs[Keys.OFFICE_NAME] = officeName.trim()
            prefs[Keys.PIN_ENABLED] = pinEnabled
            if (pinEnabled && pinCode.length == 4) {
                prefs[Keys.PIN_CODE] = pinCode
            }
            prefs[Keys.ONBOARDED] = true
        }
    }
}
