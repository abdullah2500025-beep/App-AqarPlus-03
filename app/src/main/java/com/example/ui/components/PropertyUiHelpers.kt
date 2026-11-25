package com.example.ui.components

import com.example.data.local.UnitEntity
import com.example.localization.localizedLabel

fun formatUnitSpecsSummary(unit: UnitEntity, languageCode: String): String {
    if (!unit.hasAnyPhysicalSpecs) return ""
    val isEn = languageCode == "en"
    val parts = mutableListOf<String>()
    unit.roomsCount?.takeIf { it > 0 }?.let { r ->
        parts += if (isEn) "$r Rooms" else "$r غرف"
    }
    unit.hallsCount?.takeIf { it > 0 }?.let { h ->
        parts += if (isEn) "$h Halls" else "$h صالات"
    }
    unit.bathroomsCount?.takeIf { it > 0 }?.let { b ->
        parts += if (isEn) "$b Baths" else "$b دورات مياه"
    }
    unit.kitchensCount?.takeIf { it > 0 }?.let { k ->
        parts += if (isEn) "$k Kitchens" else "$k مطبخ"
    }
    when (unit.hasAc) {
        true -> {
            val acSuffix = unit.acTypeEnum?.localizedLabel(languageCode)?.let { " ($it)" } ?: ""
            parts += if (isEn) "AC$acSuffix" else "تكييف$acSuffix"
        }
        false -> parts += if (isEn) "No AC" else "بدون تكييف"
        null -> Unit
    }
    return parts.joinToString(" • ")
}

fun compareUnitNumbersNatural(a: String, b: String): Int {
    val cleanA = normalizeDigitsForSort(a.trim())
    val cleanB = normalizeDigitsForSort(b.trim())
    val numA = Regex("(\\d+)").find(cleanA)?.groupValues?.getOrNull(1)?.toLongOrNull()
    val numB = Regex("(\\d+)").find(cleanB)?.groupValues?.getOrNull(1)?.toLongOrNull()
    if (numA != null && numB != null && numA != numB) {
        return numA.compareTo(numB)
    }
    if (cleanA.length != cleanB.length && numA != null && numB != null && numA == numB) {
        return cleanA.length.compareTo(cleanB.length)
    }
    return cleanA.compareTo(cleanB, ignoreCase = true)
}

private fun normalizeDigitsForSort(input: String): String {
    val sb = StringBuilder(input.length)
    input.forEach { ch ->
        when (ch) {
            in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
            in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}
