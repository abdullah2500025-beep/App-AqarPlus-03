package com.example.localization

import com.example.data.local.AcType
import com.example.data.local.AppFontOption
import com.example.data.local.AppLanguageOption
import com.example.data.local.CountryOption
import com.example.data.local.CurrencyOption
import com.example.data.local.DashboardQuickShortcut
import com.example.data.local.DateFormatOption
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseStatus
import com.example.data.local.LeadStatus
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
import com.example.data.local.LegalEventType
import com.example.data.local.NotificationCategory
import com.example.data.local.NumberFormatOption
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.TaskCategory
import com.example.data.local.TemplateCategory
import com.example.data.local.TenantType
import com.example.data.local.UnitNumberingStyle
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.data.local.UserRole
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode

fun l(isEn: Boolean, ar: String, en: String): String = if (isEn) en else ar

fun lLang(languageCode: String, ar: String, en: String): String = if (languageCode == "en") en else ar

fun ThemeMode.localizedLabel(lang: String): String =
    if (lang == "en") englishLabel else arabicLabel

fun AppThemePreset.localizedName(lang: String): String =
    if (lang == "en") englishName else arabicName

fun AppThemePreset.localizedSubtitle(lang: String): String = when (this) {
    AppThemePreset.EMERALD_ESTATE -> lLang(lang, arabicSubtitle, "Official emerald identity")
    AppThemePreset.ROYAL_NAVY -> lLang(lang, arabicSubtitle, "Corporate banking style")
    AppThemePreset.EXECUTIVE_GOLD -> lLang(lang, arabicSubtitle, "Warm luxury real estate")
    AppThemePreset.MODERN_PLUM -> lLang(lang, arabicSubtitle, "Balanced modern design")
}

fun AppLanguageOption.localizedLabel(lang: String): String = when (this) {
    AppLanguageOption.ARABIC -> lLang(lang, "العربية", "Arabic (العربية)")
    AppLanguageOption.ENGLISH -> "English"
}

fun DateFormatOption.localizedLabel(lang: String): String = when (this) {
    DateFormatOption.YYYY_MM_DD -> lLang(lang, exampleArabic, "2026/11/18 (Year/Month/Day)")
    DateFormatOption.DD_MM_YYYY -> lLang(lang, exampleArabic, "18/11/2026 (Day/Month/Year)")
    DateFormatOption.DD_MMM_YYYY -> lLang(lang, exampleArabic, "18 Nov 2026")
}

fun NumberFormatOption.localizedLabel(lang: String): String = when (this) {
    NumberFormatOption.LATIN -> lLang(lang, arabicLabel, "Western Digits (1,234.50)")
    NumberFormatOption.ARABIC_EASTERN -> lLang(lang, arabicLabel, "Eastern Arabic Digits (١٬٢٣٤٫٥٠)")
}

fun AppFontOption.localizedName(lang: String): String = when (this) {
    AppFontOption.CAIRO -> lLang(lang, arabicName, "Cairo")
    AppFontOption.TAJAWAL -> lLang(lang, arabicName, "Tajawal")
    AppFontOption.ALMARAI -> lLang(lang, arabicName, "Almarai")
    AppFontOption.READEX_PRO -> lLang(lang, arabicName, "Readex Pro")
    AppFontOption.AMIRI -> lLang(lang, arabicName, "Amiri")
    AppFontOption.SAUDI -> lLang(lang, arabicName, "Saudi Font (Saudi-Riyal)")
    AppFontOption.SYSTEM -> lLang(lang, arabicName, "System Default Font")
    AppFontOption.CUSTOM -> lLang(lang, arabicName, "Custom Font (External File)")
}

fun AppFontOption.localizedDescription(lang: String): String = when (this) {
    AppFontOption.CAIRO -> lLang(lang, description, "Clean geometric font for headings and numbers")
    AppFontOption.TAJAWAL -> lLang(lang, description, "Smooth modern font for reading and data")
    AppFontOption.ALMARAI -> lLang(lang, description, "High-clarity interface font")
    AppFontOption.READEX_PRO -> lLang(lang, description, "Balanced font across Arabic and English")
    AppFontOption.AMIRI -> lLang(lang, description, "Classic Naskh-inspired serif font for contracts")
    AppFontOption.SAUDI -> lLang(lang, description, "Official Saudi typeface with bundled Saudi-Riyal symbol font")
    AppFontOption.SYSTEM -> lLang(lang, description, "Use the device default typeface")
    AppFontOption.CUSTOM -> lLang(lang, description, "Use an imported TTF / OTF font file")
}

fun DashboardQuickShortcut.localizedTitle(lang: String): String = when (this) {
    DashboardQuickShortcut.ADD_TENANT -> lLang(lang, arabicTitle, "Add Tenant")
    DashboardQuickShortcut.ADD_PROPERTY -> lLang(lang, arabicTitle, "Add Property")
    DashboardQuickShortcut.ADD_PAYMENT -> lLang(lang, arabicTitle, "Issue Receipt")
    DashboardQuickShortcut.ADD_MAINTENANCE -> lLang(lang, arabicTitle, "Maintenance")
    DashboardQuickShortcut.ADD_TASK -> lLang(lang, arabicTitle, "New Task")
    DashboardQuickShortcut.ADD_LEAD -> lLang(lang, arabicTitle, "Add Lead")
}

fun DashboardQuickShortcut.localizedSubtitle(lang: String): String = when (this) {
    DashboardQuickShortcut.ADD_TENANT -> lLang(lang, arabicSubtitle, "Lease & payment schedule")
    DashboardQuickShortcut.ADD_PROPERTY -> lLang(lang, arabicSubtitle, "New building or unit")
    DashboardQuickShortcut.ADD_PAYMENT -> lLang(lang, arabicSubtitle, "Collect rent or fees")
    DashboardQuickShortcut.ADD_MAINTENANCE -> lLang(lang, arabicSubtitle, "Report repair or expense")
    DashboardQuickShortcut.ADD_TASK -> lLang(lang, arabicSubtitle, "Calendar task or reminder")
    DashboardQuickShortcut.ADD_LEAD -> lLang(lang, arabicSubtitle, "Prospect & follow-up")
}

fun CurrencyOption.localizedName(lang: String): String = if (lang == "en") {
    when (code) {
        "SAR" -> "Saudi Riyal"
        "AED" -> "UAE Dirham"
        "KWD" -> "Kuwaiti Dinar"
        "QAR" -> "Qatari Riyal"
        "OMR" -> "Omani Rial"
        "BHD" -> "Bahraini Dinar"
        "EGP" -> "Egyptian Pound"
        "JOD" -> "Jordanian Dinar"
        "USD" -> "US Dollar"
        "EUR" -> "Euro"
        "GBP" -> "British Pound"
        "TRY" -> "Turkish Lira"
        else -> code
    }
} else arabicName

fun CountryOption.localizedName(lang: String): String = if (lang == "en") {
    when (code) {
        "SA" -> "Saudi Arabia"
        "AE" -> "United Arab Emirates"
        "KW" -> "Kuwait"
        "QA" -> "Qatar"
        "OM" -> "Oman"
        "BH" -> "Bahrain"
        "EG" -> "Egypt"
        "JO" -> "Jordan"
        else -> "Other Country"
    }
} else arabicName

fun PropertyType.localizedLabel(lang: String): String = when (this) {
    PropertyType.APARTMENT_BUILDING -> lLang(lang, arabicLabel, "Apartment Building")
    PropertyType.RESIDENTIAL_COMPLEX -> lLang(lang, arabicLabel, "Residential Complex")
    PropertyType.VILLA_COMPLEX -> lLang(lang, arabicLabel, "Villa Complex")
    PropertyType.VILLA -> lLang(lang, arabicLabel, "Villa")
    PropertyType.DUPLEX -> lLang(lang, arabicLabel, "Duplex")
    PropertyType.RESIDENTIAL_TOWER -> lLang(lang, arabicLabel, "Residential Tower")
    PropertyType.COMMERCIAL -> lLang(lang, arabicLabel, "Commercial Building")
    PropertyType.MIXED -> lLang(lang, arabicLabel, "Mixed-Use Building")
    PropertyType.WAREHOUSE -> lLang(lang, arabicLabel, "Warehouse / Showroom")
}

fun UnitNumberingStyle.localizedLabel(lang: String): String =
    if (lang == "en") englishLabel else arabicLabel

fun AcType.localizedLabel(lang: String): String =
    if (lang == "en") englishLabel else arabicLabel

fun UnitStatus.localizedLabel(lang: String): String = when (this) {
    UnitStatus.VACANT -> lLang(lang, arabicLabel, "Vacant")
    UnitStatus.OCCUPIED -> lLang(lang, arabicLabel, "Occupied")
    UnitStatus.MAINTENANCE -> lLang(lang, arabicLabel, "Maintenance")
    UnitStatus.NOT_ELIGIBLE -> lLang(lang, arabicLabel, "Not Eligible")
}

fun RentBasis.localizedLabel(lang: String): String = when (this) {
    RentBasis.MONTHLY -> lLang(lang, arabicLabel, "Monthly")
    RentBasis.ANNUAL -> lLang(lang, arabicLabel, "Annual")
}

fun PaymentCycle.localizedLabel(lang: String): String = when (this) {
    PaymentCycle.MONTHLY -> lLang(lang, arabicLabel, "Monthly")
    PaymentCycle.QUARTERLY -> lLang(lang, arabicLabel, "Quarterly")
    PaymentCycle.SEMI_ANNUALLY -> lLang(lang, arabicLabel, "Semi-Annual")
    PaymentCycle.ANNUALLY -> lLang(lang, arabicLabel, "Annual")
    PaymentCycle.CUSTOM -> lLang(lang, arabicLabel, "Custom Schedule")
}

fun TenantType.localizedLabel(lang: String): String =
    if (lang == "en") englishLabel else arabicLabel

fun PaymentCategory.localizedLabel(lang: String): String = when (this) {
    PaymentCategory.RENT -> lLang(lang, arabicLabel, "Rent")
    PaymentCategory.ADVANCE -> lLang(lang, arabicLabel, "Advance Deposit")
    PaymentCategory.SECURITY_DEPOSIT -> lLang(lang, arabicLabel, "Security Deposit")
    PaymentCategory.BROKERAGE_FEE -> lLang(lang, arabicLabel, "Brokerage / Commission Fee")
    PaymentCategory.CANCELLATION_FEE -> lLang(lang, arabicLabel, "Early Cancellation / Penalty")
    PaymentCategory.DEBT -> lLang(lang, arabicLabel, "Remaining Debt")
    PaymentCategory.OTHER_FEE -> lLang(lang, arabicLabel, "Other Fees")
}

fun PaymentStatus.localizedLabel(lang: String): String = when (this) {
    PaymentStatus.PAID -> lLang(lang, arabicLabel, "Paid")
    PaymentStatus.PENDING -> lLang(lang, arabicLabel, "Pending")
    PaymentStatus.OVERDUE -> lLang(lang, arabicLabel, "Overdue")
    PaymentStatus.REVERSED -> lLang(lang, arabicLabel, "Reversed")
}

fun PaymentMethod.localizedLabel(lang: String): String = when (this) {
    PaymentMethod.BANK_TRANSFER -> lLang(lang, arabicLabel, "Bank Transfer")
    PaymentMethod.MADA -> lLang(lang, arabicLabel, "Card / Mada")
    PaymentMethod.CASH -> lLang(lang, arabicLabel, "Cash")
    PaymentMethod.CHEQUE -> lLang(lang, arabicLabel, "Cheque")
    PaymentMethod.EJAR_PLATFORM -> lLang(lang, arabicLabel, "Ejar Platform")
}

fun PropertyCardColor.localizedLabel(lang: String): String = when (this) {
    PropertyCardColor.DEFAULT -> lLang(lang, arabicLabel, "Default")
    PropertyCardColor.SAGE -> lLang(lang, arabicLabel, "Sage Green")
    PropertyCardColor.SKY -> lLang(lang, arabicLabel, "Sky Blue")
    PropertyCardColor.SAND -> lLang(lang, arabicLabel, "Warm Sand")
    PropertyCardColor.LAVENDER -> lLang(lang, arabicLabel, "Soft Lavender")
    PropertyCardColor.ROSE -> lLang(lang, arabicLabel, "Earthy Rose")
    PropertyCardColor.SLATE -> lLang(lang, arabicLabel, "Slate Blue")
    PropertyCardColor.TEAL -> lLang(lang, arabicLabel, "Soft Teal")
}

fun ExpenseCategory.localizedLabel(lang: String): String = when (this) {
    ExpenseCategory.MAINTENANCE -> lLang(lang, arabicLabel, "Maintenance & Repair")
    ExpenseCategory.UTILITIES -> lLang(lang, arabicLabel, "Utilities (Water & Electricity)")
    ExpenseCategory.CLEANING -> lLang(lang, arabicLabel, "Cleaning & Security")
    ExpenseCategory.TAX_FEES -> lLang(lang, arabicLabel, "Taxes & Government Fees")
    ExpenseCategory.OTHER -> lLang(lang, arabicLabel, "Other Expenses")
}

fun ExpenseStatus.localizedLabel(lang: String): String = when (this) {
    ExpenseStatus.PAID -> lLang(lang, arabicLabel, "Paid")
    ExpenseStatus.PENDING -> lLang(lang, arabicLabel, "In Progress / Due")
}

fun TaskCategory.localizedLabel(lang: String): String = when (this) {
    TaskCategory.COLLECTION -> lLang(lang, arabicLabel, "Collection Follow-up")
    TaskCategory.MAINTENANCE -> lLang(lang, arabicLabel, "Maintenance Visit")
    TaskCategory.VIEWING -> lLang(lang, arabicLabel, "Unit Viewing")
    TaskCategory.RENEWAL -> lLang(lang, arabicLabel, "Lease Renewal")
    TaskCategory.GENERAL -> lLang(lang, arabicLabel, "General Task")
}

fun TemplateCategory.localizedLabel(lang: String): String = when (this) {
    TemplateCategory.RENT_REMINDER -> lLang(lang, arabicLabel, "Rent Reminder")
    TemplateCategory.OVERDUE_NOTICE -> lLang(lang, arabicLabel, "Overdue Notice")
    TemplateCategory.RENEWAL -> lLang(lang, arabicLabel, "Lease Renewal")
    TemplateCategory.WELCOME -> lLang(lang, arabicLabel, "Tenant Welcome")
    TemplateCategory.MAINTENANCE -> lLang(lang, arabicLabel, "Maintenance Visit")
    TemplateCategory.CUSTOM -> lLang(lang, arabicLabel, "Custom Template")
}

fun UserRole.localizedLabel(lang: String): String = when (this) {
    UserRole.OWNER -> lLang(lang, arabicLabel, "Property Owner")
    UserRole.MANAGER -> lLang(lang, arabicLabel, "Property Manager")
    UserRole.ACCOUNTANT -> lLang(lang, arabicLabel, "Financial Accountant")
    UserRole.STAFF -> lLang(lang, arabicLabel, "Staff / Agent")
}

fun LeadStatus.localizedLabel(lang: String): String = when (this) {
    LeadStatus.NEW -> lLang(lang, arabicLabel, "New Lead")
    LeadStatus.CONTACTED -> lLang(lang, arabicLabel, "Contacted")
    LeadStatus.VIEWING_SCHEDULED -> lLang(lang, arabicLabel, "Viewing Scheduled")
    LeadStatus.APPROVED -> lLang(lang, arabicLabel, "Approved / Converted")
    LeadStatus.CANCELLED -> lLang(lang, arabicLabel, "Cancelled / Excluded")
}

fun NotificationCategory.localizedTitle(lang: String): String = when (this) {
    NotificationCategory.RENT_PAYMENT -> lLang(lang, arabicTitle, "Rent & Payment Dues")
    NotificationCategory.CONTRACT_EXPIRY -> lLang(lang, arabicTitle, "Lease Expiries")
    NotificationCategory.TASK_REMINDER -> lLang(lang, arabicTitle, "Tasks & Appointments")
    NotificationCategory.MAINTENANCE -> lLang(lang, arabicTitle, "Maintenance & Expenses")
}

fun NotificationCategory.localizedDescription(lang: String): String = when (this) {
    NotificationCategory.RENT_PAYMENT -> lLang(lang, description, "Alerts for upcoming and overdue rent payments")
    NotificationCategory.CONTRACT_EXPIRY -> lLang(lang, description, "Alerts for expiring and expired lease contracts")
    NotificationCategory.TASK_REMINDER -> lLang(lang, description, "Reminders for scheduled tasks and property viewings")
    NotificationCategory.MAINTENANCE -> lLang(lang, description, "Alerts for pending maintenance and due expenses")
}

fun UnitPersonRole.localizedLabel(lang: String): String =
    if (lang == "en") englishLabel else arabicLabel

fun LegalActionType.localizedLabel(lang: String): String =
    if (lang == "en") englishLabel else arabicLabel

fun LegalActionStatus.localizedLabel(lang: String): String =
    if (lang == "en") englishLabel else arabicLabel

fun LegalEventType.localizedLabel(lang: String): String =
    if (lang == "en") englishLabel else arabicLabel
