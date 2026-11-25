package com.example.localization

import androidx.compose.runtime.Composable
import com.example.ui.theme.LocalAppLanguage

@Composable
fun tr(ar: String, en: String): String = if (LocalAppLanguage.current == "en") en else ar

fun formatFloorDisplay(rawFloor: String, languageCode: String): String {
    if (languageCode != "en") return rawFloor
    val trimmed = rawFloor.trim()
    val lower = trimmed.lowercase()
    return when {
        trimmed in setOf("الأرضي", "أرضي") || lower == "ground" || lower == "g" -> "Ground"
        trimmed == "أرضي + أول" -> "Ground + 1st"
        trimmed == "الأول" -> "1st"
        trimmed == "الثاني" -> "2nd"
        trimmed == "الثالث" -> "3rd"
        trimmed == "الرابع" -> "4th"
        trimmed == "الخامس" -> "5th"
        trimmed == "السادس" -> "6th"
        trimmed == "السابع" -> "7th"
        trimmed == "الثامن" -> "8th"
        trimmed == "التاسع" -> "9th"
        trimmed == "العاشر" -> "10th"
        lower.contains("قبو") || lower.contains("بدروم") || lower.contains("سرداب") || lower.contains("basement") -> {
            val digits = trimmed.filter { it.isDigit() }
            if (digits.isNotEmpty()) "Basement $digits" else "Basement"
        }
        lower.contains("ميزانين") || lower.contains("mezzanine") -> {
            val digits = trimmed.filter { it.isDigit() }
            if (digits.isNotEmpty()) "Mezzanine $digits" else "Mezzanine"
        }
        lower.contains("ملحق") || lower.contains("annex") -> "Annex"
        lower.contains("سطح") || lower.contains("روف") || lower.contains("roof") -> "Roof"
        trimmed.startsWith("الدور ") -> "Floor ${trimmed.removePrefix("الدور ").trim()}"
        else -> trimmed
    }
}

fun formatUnitDisplayNumber(unitNumber: String, languageCode: String): String {
    if (languageCode != "en") return unitNumber
    val trimmed = unitNumber.trim()
    return when {
        trimmed.startsWith("فيلا ") -> "Villa ${trimmed.removePrefix("فيلا ").trim()}"
        trimmed.startsWith("شقة ") -> "Apt ${trimmed.removePrefix("شقة ").trim()}"
        trimmed.startsWith("محل ") -> "Shop ${trimmed.removePrefix("محل ").trim()}"
        trimmed.startsWith("مكتب ") -> "Office ${trimmed.removePrefix("مكتب ").trim()}"
        else -> trimmed
    }
}

fun localizeReceiptCategoryStyleLabel(key: String, languageCode: String): String {
    return when (key) {
        "CLASSIC_EMERALD" -> lLang(languageCode, "كلاسيكي زمردي", "Classic Emerald")
        "MODERN_MINIMAL" -> lLang(languageCode, "عصري بسيط", "Modern Minimal")
        "EXECUTIVE_BORDERED" -> lLang(languageCode, "تنفيذي مؤطر", "Executive Bordered")
        else -> key
    }
}

fun localizeDefaultSystemText(text: String, languageCode: String): String {
    if (languageCode != "en") return text
    return when (text.trim()) {
        "دفعة مجدولة" -> "Scheduled Payment"
        "شكراً لتعاملكم معنا • هذا السند صادر إلكترونياً" ->
            "Thank you for your business • Electronically issued receipt"
        "عمولة السعي / الوساطة للعقد" -> "Contract brokerage commission fee"
        "شرط جزائي / رسوم إلغاء مبكر للعقد" -> "Early contract cancellation penalty"
        else -> text
    }
}
