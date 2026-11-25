package com.example.ui.theme

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AppFontOption
import com.example.data.local.DEFAULT_APP_FONT_SCALE
import com.example.data.local.normalizeAppFontScale
import java.io.File
import java.util.concurrent.ConcurrentHashMap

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
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_bold, FontWeight.ExtraBold)
)

val TajawalFontFamily = FontFamily(
    Font(R.font.tajawal, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_medium, FontWeight.SemiBold),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_bold, FontWeight.ExtraBold)
)

val AlmaraiFontFamily = FontFamily(
    Font(R.font.almarai, FontWeight.Normal),
    Font(R.font.almarai, FontWeight.Medium),
    Font(R.font.almarai_bold, FontWeight.SemiBold),
    Font(R.font.almarai_bold, FontWeight.Bold),
    Font(R.font.almarai_extrabold, FontWeight.ExtraBold)
)

val ReadexProFontFamily = FontFamily(
    Font(R.font.readex_pro, FontWeight.Normal),
    Font(R.font.readex_pro_medium, FontWeight.Medium),
    Font(R.font.readex_pro_semibold, FontWeight.SemiBold),
    Font(R.font.readex_pro_bold, FontWeight.Bold),
    Font(R.font.readex_pro_bold, FontWeight.ExtraBold)
)

val AmiriFontFamily = FontFamily(
    Font(R.font.amiri, FontWeight.Normal),
    Font(R.font.amiri, FontWeight.Medium),
    Font(R.font.amiri_bold, FontWeight.SemiBold),
    Font(R.font.amiri_bold, FontWeight.Bold),
    Font(R.font.amiri_bold, FontWeight.ExtraBold)
)

val SaudiFontFamily = FontFamily(
    Font(R.font.saudi, FontWeight.Normal),
    Font(R.font.saudi_medium, FontWeight.Medium),
    Font(R.font.saudi_semibold, FontWeight.SemiBold),
    Font(R.font.saudi_bold, FontWeight.Bold),
    Font(R.font.saudi_bold, FontWeight.ExtraBold)
)

val JakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans, FontWeight.ExtraBold)
)

private val customFontCache = ConcurrentHashMap<String, Pair<Long, FontFamily>>()

fun loadCustomFontFamily(customFontPath: String): FontFamily? {
    if (customFontPath.isBlank()) return null
    val file = File(customFontPath)
    if (!file.exists()) {
        customFontCache.remove(customFontPath)
        return null
    }
    val modified = file.lastModified()
    customFontCache[customFontPath]?.let { (cachedTime, cachedFamily) ->
        if (cachedTime == modified) return cachedFamily
    }
    val loaded = runCatching {
        FontFamily(
            Font(file, weight = FontWeight.Normal),
            Font(file, weight = FontWeight.Medium),
            Font(file, weight = FontWeight.SemiBold),
            Font(file, weight = FontWeight.Bold),
            Font(file, weight = FontWeight.ExtraBold)
        )
    }.getOrNull() ?: runCatching {
        FontFamily(Typeface.createFromFile(file))
    }.getOrNull()
    if (loaded != null) {
        customFontCache[customFontPath] = modified to loaded
    }
    return loaded
}

fun fontFamilyForOption(appFontKey: String, customFontPath: String = ""): FontFamily {
    return when (AppFontOption.fromKey(appFontKey)) {
        AppFontOption.CAIRO -> CairoFontFamily
        AppFontOption.TAJAWAL -> TajawalFontFamily
        AppFontOption.ALMARAI -> AlmaraiFontFamily
        AppFontOption.READEX_PRO -> ReadexProFontFamily
        AppFontOption.AMIRI -> AmiriFontFamily
        AppFontOption.SAUDI -> SaudiFontFamily
        AppFontOption.SYSTEM -> FontFamily.Default
        AppFontOption.CUSTOM -> loadCustomFontFamily(customFontPath) ?: CairoFontFamily
    }
}

private val DefaultBilingualLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

fun typographyForAppFont(
    appFontKey: String,
    customFontPath: String = "",
    fontScale: Float = DEFAULT_APP_FONT_SCALE,
    languageCode: String = "ar"
): Typography {
    val option = AppFontOption.fromKey(appFontKey)
    val activeFamily = fontFamilyForOption(appFontKey, customFontPath)
    val normalizedScale = normalizeAppFontScale(fontScale)

    // Optical balance per typeface: classic Naskh serif (Amiri) and compact Tajawal have
    // smaller optical x-height / taller Arabic ascenders & diacritics.
    val opticalSizeMultiplier = when (option) {
        AppFontOption.AMIRI -> 1.05f
        AppFontOption.TAJAWAL -> 1.03f
        else -> 1.0f
    }
    val lineHeightMultiplier = when (option) {
        AppFontOption.AMIRI -> 1.06f
        else -> 1.0f
    }
    val effectiveScale = normalizedScale * opticalSizeMultiplier

    // Never add non-zero letterSpacing to cursive Arabic text so glyph joining stays seamless.
    val isEnglish = languageCode == "en"
    fun ls(enSp: Float): TextUnit = if (isEnglish) enSp.sp else 0.sp

    fun role(
        baseSizeSp: Float,
        baseLineHeightSp: Float,
        weight: FontWeight,
        enLetterSpacingSp: Float = 0f
    ): TextStyle {
        val sz = (baseSizeSp * effectiveScale).sp
        val lh = (baseLineHeightSp * effectiveScale * lineHeightMultiplier).sp
        return TextStyle(
            fontFamily = activeFamily,
            fontWeight = weight,
            fontSize = sz,
            lineHeight = lh,
            letterSpacing = ls(enLetterSpacingSp),
            lineHeightStyle = DefaultBilingualLineHeightStyle
        )
    }

    return Typography(
        displayLarge = role(30f, 40f, FontWeight.ExtraBold, -0.25f),
        displayMedium = role(26f, 35f, FontWeight.ExtraBold, -0.15f),
        displaySmall = role(24f, 32f, FontWeight.Bold, 0f),
        headlineLarge = role(22f, 31f, FontWeight.Bold, 0f),
        headlineMedium = role(20f, 28f, FontWeight.Bold, 0f),
        headlineSmall = role(18f, 26f, FontWeight.Bold, 0f),
        titleLarge = role(17f, 25f, FontWeight.Bold, 0f),
        titleMedium = role(16f, 23f, FontWeight.SemiBold, 0.05f),
        titleSmall = role(14f, 21f, FontWeight.SemiBold, 0.05f),
        bodyLarge = role(15f, 23f, FontWeight.Normal, 0.1f),
        bodyMedium = role(14f, 21f, FontWeight.Normal, 0.1f),
        bodySmall = role(12.5f, 18f, FontWeight.Normal, 0.15f),
        labelLarge = role(13.5f, 19f, FontWeight.SemiBold, 0.1f),
        labelMedium = role(12f, 17f, FontWeight.SemiBold, 0.2f),
        labelSmall = role(11f, 16f, FontWeight.Medium, 0.25f)
    )
}

val AppTypography = typographyForAppFont(AppFontOption.CAIRO.key)
