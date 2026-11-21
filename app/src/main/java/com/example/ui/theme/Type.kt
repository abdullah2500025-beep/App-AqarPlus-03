package com.example.ui.theme

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AppFontOption
import java.io.File

val SaudiRiyalFontFamily = FontFamily(
    Font(R.font.saudi_riyal, FontWeight.Normal),
    Font(R.font.saudi_riyal, FontWeight.Medium),
    Font(R.font.saudi_riyal_bold, FontWeight.SemiBold),
    Font(R.font.saudi_riyal_bold, FontWeight.Bold),
    Font(R.font.saudi_riyal_bold, FontWeight.ExtraBold)
)

object SaudiRiyalFontSupport {
    const val SYMBOL_CHAR: Char = '\u20C1'
    const val SYMBOL_STRING: String = "\u20C1"
    const val FALLBACK_SYMBOL: String = "ر.س"

    @Volatile
    private var cachedRegular: Typeface? = null

    @Volatile
    private var cachedBold: Typeface? = null

    @Volatile
    private var cachedBundledCmapValid: Boolean? = null

    fun isSaudiRiyalCurrency(currencySymbol: String?): Boolean {
        val clean = currencySymbol?.trim().orEmpty()
        return clean.isEmpty() ||
            clean == FALLBACK_SYMBOL ||
            clean == SYMBOL_STRING ||
            clean.equals("SAR", ignoreCase = true) ||
            clean == "ريال" ||
            clean == "ريال سعودي"
    }

    fun loadTypeface(context: Context, bold: Boolean = false): Typeface? {
        val existing = if (bold) cachedBold else cachedRegular
        if (existing != null) return existing
        val loaded = runCatching {
            ResourcesCompat.getFont(
                context,
                if (bold) R.font.saudi_riyal_bold else R.font.saudi_riyal
            )
        }.getOrNull()
        if (loaded != null) {
            if (bold) cachedBold = loaded else cachedRegular = loaded
        }
        return loaded
    }

    fun verifyBundledCmapSupportsSymbol(context: Context): Boolean {
        cachedBundledCmapValid?.let { return it }
        val valid = runCatching {
            context.resources.openRawResource(R.font.saudi_riyal).use { input ->
                val bytes = input.readBytes()
                sfntHasGlyphForCodePoint(bytes, SYMBOL_CHAR.code)
            }
        }.getOrDefault(false)
        cachedBundledCmapValid = valid
        return valid
    }

    fun isGlyphSupported(
        context: Context,
        forceFallback: Boolean = false,
        customGlyphProbe: ((Typeface, String) -> Boolean)? = null
    ): Boolean {
        if (forceFallback) return false
        val tf = loadTypeface(context, bold = false) ?: return false
        if (customGlyphProbe != null) {
            return customGlyphProbe(tf, SYMBOL_STRING)
        }
        val paintSupports = runCatching {
            Paint().apply { typeface = tf }.hasGlyph(SYMBOL_STRING)
        }.getOrDefault(false)
        return paintSupports || verifyBundledCmapSupportsSymbol(context)
    }

    internal fun clearCacheForTest() {
        cachedRegular = null
        cachedBold = null
        cachedBundledCmapValid = null
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int {
        if (offset + 2 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
    }

    private fun readU32(bytes: ByteArray, offset: Int): Long {
        if (offset + 4 > bytes.size) return 0L
        return ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
    }

    private fun sfntHasGlyphForCodePoint(bytes: ByteArray, codePoint: Int): Boolean {
        if (bytes.size < 12) return false
        val numTables = readU16(bytes, 4)
        var cmapOffset = -1
        for (i in 0 until numTables) {
            val recOffset = 12 + i * 16
            if (recOffset + 16 > bytes.size) break
            val tag = String(bytes, recOffset, 4, Charsets.US_ASCII)
            if (tag == "cmap") {
                cmapOffset = readU32(bytes, recOffset + 8).toInt()
                break
            }
        }
        if (cmapOffset < 0 || cmapOffset + 4 > bytes.size) return false
        val numSubtables = readU16(bytes, cmapOffset + 2)
        for (i in 0 until numSubtables) {
            val subRec = cmapOffset + 4 + i * 8
            if (subRec + 8 > bytes.size) break
            val subOffset = cmapOffset + readU32(bytes, subRec + 4).toInt()
            if (subOffset + 4 > bytes.size) continue
            val format = readU16(bytes, subOffset)
            if (format == 4 && subOffset + 14 <= bytes.size) {
                val segCount = readU16(bytes, subOffset + 6) / 2
                val endCodesStart = subOffset + 14
                val startCodesStart = endCodesStart + segCount * 2 + 2
                val idDeltaStart = startCodesStart + segCount * 2
                val idRangeOffsetStart = idDeltaStart + segCount * 2
                for (s in 0 until segCount) {
                    val endCode = readU16(bytes, endCodesStart + s * 2)
                    val startCode = readU16(bytes, startCodesStart + s * 2)
                    if (codePoint in startCode..endCode) {
                        val idDelta = readU16(bytes, idDeltaStart + s * 2).toShort().toInt()
                        val rangeOffset = readU16(bytes, idRangeOffsetStart + s * 2)
                        val gid = if (rangeOffset == 0) {
                            (codePoint + idDelta) and 0xFFFF
                        } else {
                            val glyphOffset = (idRangeOffsetStart + s * 2) + rangeOffset + (codePoint - startCode) * 2
                            val rawGid = readU16(bytes, glyphOffset)
                            if (rawGid == 0) 0 else (rawGid + idDelta) and 0xFFFF
                        }
                        if (gid > 0) return true
                    }
                }
            } else if (format == 12 && subOffset + 16 <= bytes.size) {
                val nGroups = readU32(bytes, subOffset + 12).toInt()
                for (g in 0 until nGroups) {
                    val gOff = subOffset + 16 + g * 12
                    if (gOff + 12 > bytes.size) break
                    val startChar = readU32(bytes, gOff).toInt()
                    val endChar = readU32(bytes, gOff + 4).toInt()
                    val startGlyph = readU32(bytes, gOff + 8).toInt()
                    if (codePoint in startChar..endChar) {
                        val gid = startGlyph + (codePoint - startChar)
                        if (gid > 0) return true
                    }
                }
            }
        }
        return false
    }
}

val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Medium),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold),
    Font(R.font.cairo, FontWeight.ExtraBold)
)

val TajawalFontFamily = FontFamily(
    Font(R.font.tajawal, FontWeight.Normal),
    Font(R.font.tajawal, FontWeight.Medium),
    Font(R.font.tajawal, FontWeight.SemiBold),
    Font(R.font.tajawal, FontWeight.Bold),
    Font(R.font.tajawal, FontWeight.ExtraBold)
)

val AlmaraiFontFamily = FontFamily(
    Font(R.font.almarai, FontWeight.Normal),
    Font(R.font.almarai, FontWeight.Medium),
    Font(R.font.almarai, FontWeight.SemiBold),
    Font(R.font.almarai, FontWeight.Bold),
    Font(R.font.almarai, FontWeight.ExtraBold)
)

val ReadexProFontFamily = FontFamily(
    Font(R.font.readex_pro, FontWeight.Normal),
    Font(R.font.readex_pro, FontWeight.Medium),
    Font(R.font.readex_pro, FontWeight.SemiBold),
    Font(R.font.readex_pro, FontWeight.Bold),
    Font(R.font.readex_pro, FontWeight.ExtraBold)
)

val AmiriFontFamily = FontFamily(
    Font(R.font.amiri, FontWeight.Normal),
    Font(R.font.amiri, FontWeight.Medium),
    Font(R.font.amiri, FontWeight.SemiBold),
    Font(R.font.amiri, FontWeight.Bold),
    Font(R.font.amiri, FontWeight.ExtraBold)
)

val JakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans, FontWeight.ExtraBold)
)

fun loadCustomFontFamily(customFontPath: String): FontFamily? {
    if (customFontPath.isBlank()) return null
    val file = File(customFontPath)
    if (!file.exists()) return null
    return runCatching {
        FontFamily(Typeface.createFromFile(file))
    }.getOrNull()
}

fun fontFamilyForOption(appFontKey: String, customFontPath: String = ""): FontFamily {
    return when (AppFontOption.fromKey(appFontKey)) {
        AppFontOption.CAIRO -> CairoFontFamily
        AppFontOption.TAJAWAL -> TajawalFontFamily
        AppFontOption.ALMARAI -> AlmaraiFontFamily
        AppFontOption.READEX_PRO -> ReadexProFontFamily
        AppFontOption.AMIRI -> AmiriFontFamily
        AppFontOption.SYSTEM -> FontFamily.Default
        AppFontOption.CUSTOM -> loadCustomFontFamily(customFontPath) ?: CairoFontFamily
    }
}

fun typographyForAppFont(appFontKey: String, customFontPath: String = ""): Typography {
    val bodyFamily = fontFamilyForOption(appFontKey, customFontPath)
    val displayFamily = if (appFontKey == AppFontOption.CAIRO.key) JakartaFontFamily else bodyFamily

    return Typography(
        displayLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 32.sp,
            lineHeight = 40.sp
        ),
        displayMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 26.sp,
            lineHeight = 34.sp
        ),
        headlineLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 32.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            lineHeight = 28.sp
        ),
        titleLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            lineHeight = 26.sp
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 24.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 24.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 22.sp
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 18.sp
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
    )
}

val AppTypography = typographyForAppFont(AppFontOption.CAIRO.key)
