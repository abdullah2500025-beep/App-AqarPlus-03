package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import com.example.data.local.PropertyCardColor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class AppThemePreset(
    val arabicName: String,
    val arabicSubtitle: String,
    val englishName: String
) {
    EMERALD_ESTATE("الزمرد الكلاسيكي", "الهوية الخضراء الرسمية", "Emerald Classic"),
    ROYAL_NAVY("الأزرق الملكي", "طابع مصرفي مؤسسي", "Royal Navy"),
    EXECUTIVE_GOLD("الذهبي التنفيذي", "فخامة العقار الدافئة", "Executive Gold"),
    MODERN_PLUM("الأرجواني الهادئ", "تصميم عصري متوازن", "Modern Plum");

    companion object {
        fun fromKey(key: String): AppThemePreset = when (key) {
            "EMERALD_NIGHT" -> EMERALD_ESTATE
            "OBSIDIAN_GOLD" -> EXECUTIVE_GOLD
            else -> entries.find { it.name == key } ?: EMERALD_ESTATE
        }
    }
}

data class AppPalette(
    val primary: Color,
    val onPrimary: Color,
    val primaryAccent: Color,
    val primaryDeep: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryAccent: Color,
    val tertiary: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val onHero: Color,
    val amberBorder: Color,
    val amberBackground: Color,
    val amberText: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val canvasBg: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val fieldContainer: Color,
    val border: Color,
    val inputBorder: Color,
    val progressTrack: Color,
    val shadowColor: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val successBg: Color,
    val successBorder: Color,
    val successText: Color,
    val isDark: Boolean
)

private fun linearizeChannel(channel: Float): Double {
    val c = channel.toDouble()
    return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

fun relativeLuminance(color: Color): Double {
    val r = linearizeChannel(color.red)
    val g = linearizeChannel(color.green)
    val b = linearizeChannel(color.blue)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

fun wcagContrastRatio(foreground: Color, background: Color): Double {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

fun ensureMinContrast(
    foreground: Color,
    background: Color,
    minRatio: Double = 4.5,
    preferLight: Boolean? = null
): Color {
    if (wcagContrastRatio(foreground, background) >= minRatio) {
        return foreground
    }
    val bgLum = relativeLuminance(background)
    val targetAnchor = when (preferLight) {
        true -> Color.White
        false -> Color(0xFF0B1118)
        null -> if (bgLum < 0.18) Color.White else Color(0xFF0B1118)
    }
    for (step in 1..20) {
        val candidate = lerp(foreground, targetAnchor, step / 20f)
        if (wcagContrastRatio(candidate, background) >= minRatio) {
            return candidate
        }
    }
    return targetAnchor
}

private fun pickBestForeground(background: Color, lightCandidate: Color = Color.White, darkCandidate: Color = Color(0xFF0B1118)): Color {
    val lightRatio = wcagContrastRatio(lightCandidate, background)
    val darkRatio = wcagContrastRatio(darkCandidate, background)
    return if (lightRatio >= darkRatio) lightCandidate else darkCandidate
}

val EmeraldLightPalette = AppPalette(
    primary = Color(0xFF146342),
    onPrimary = Color.White,
    primaryAccent = Color(0xFF115E3F),
    primaryDeep = Color(0xFF004A2E),
    secondary = Color(0xFF166544),
    onSecondary = Color.White,
    secondaryAccent = Color(0xFF166544),
    tertiary = Color(0xFFB45309),
    heroGradientStart = Color(0xFF146342),
    heroGradientEnd = Color(0xFF004A2E),
    onHero = Color.White,
    amberBorder = Color(0xFFF59E0B),
    amberBackground = Color(0xFFFFFBEB),
    amberText = Color(0xFF78350F),
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF475569),
    canvasBg = Color(0xFFF5F7F6),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFEDF2F0),
    fieldContainer = Color(0xFFF9FBFA),
    border = Color(0xFFD4DEE0),
    inputBorder = Color(0xFF94A3B8),
    progressTrack = Color(0xFFE2E8EC),
    shadowColor = Color(0xFF0F172A),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    successBg = Color(0xFFECFDF5),
    successBorder = Color(0xFF6EE7B7),
    successText = Color(0xFF065F46),
    isDark = false
)

val RoyalNavyPalette = AppPalette(
    primary = Color(0xFF1E3A8A),
    onPrimary = Color.White,
    primaryAccent = Color(0xFF1E3A8A),
    primaryDeep = Color(0xFF0F172A),
    secondary = Color(0xFF1D4ED8),
    onSecondary = Color.White,
    secondaryAccent = Color(0xFF1D4ED8),
    tertiary = Color(0xFFB45309),
    heroGradientStart = Color(0xFF1E3A8A),
    heroGradientEnd = Color(0xFF0F172A),
    onHero = Color.White,
    amberBorder = Color(0xFFF59E0B),
    amberBackground = Color(0xFFFFFBEB),
    amberText = Color(0xFF78350F),
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF475569),
    canvasBg = Color(0xFFF3F6FB),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFE9EFF8),
    fieldContainer = Color(0xFFF8FAFE),
    border = Color(0xFFD2DCEB),
    inputBorder = Color(0xFF8EA1BE),
    progressTrack = Color(0xFFDCE5F2),
    shadowColor = Color(0xFF0F172A),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    successBg = Color(0xFFEFF6FF),
    successBorder = Color(0xFF93C5FD),
    successText = Color(0xFF1E40AF),
    isDark = false
)

val ExecutiveGoldPalette = AppPalette(
    primary = Color(0xFF854D0E),
    onPrimary = Color.White,
    primaryAccent = Color(0xFF854D0E),
    primaryDeep = Color(0xFF451A03),
    secondary = Color(0xFF8C5306),
    onSecondary = Color.White,
    secondaryAccent = Color(0xFF8C5306),
    tertiary = Color(0xFFA14A08),
    heroGradientStart = Color(0xFF854D0E),
    heroGradientEnd = Color(0xFF451A03),
    onHero = Color.White,
    amberBorder = Color(0xFFF59E0B),
    amberBackground = Color(0xFFFFFBEB),
    amberText = Color(0xFF78350F),
    textPrimary = Color(0xFF1C1917),
    textMuted = Color(0xFF57534E),
    canvasBg = Color(0xFFFAF7F2),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF2EDE4),
    fieldContainer = Color(0xFFFCFBF8),
    border = Color(0xFFDCD3C4),
    inputBorder = Color(0xFFA19784),
    progressTrack = Color(0xFFE8E0D3),
    shadowColor = Color(0xFF291D0E),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    successBg = Color(0xFFECFDF5),
    successBorder = Color(0xFF6EE7B7),
    successText = Color(0xFF065F46),
    isDark = false
)

val ModernPlumPalette = AppPalette(
    primary = Color(0xFF5B21B6),
    onPrimary = Color.White,
    primaryAccent = Color(0xFF5B21B6),
    primaryDeep = Color(0xFF2E1065),
    secondary = Color(0xFF6D28D9),
    onSecondary = Color.White,
    secondaryAccent = Color(0xFF6D28D9),
    tertiary = Color(0xFFB45309),
    heroGradientStart = Color(0xFF5B21B6),
    heroGradientEnd = Color(0xFF2E1065),
    onHero = Color.White,
    amberBorder = Color(0xFFF59E0B),
    amberBackground = Color(0xFFFFFBEB),
    amberText = Color(0xFF78350F),
    textPrimary = Color(0xFF1E1B4B),
    textMuted = Color(0xFF4B5563),
    canvasBg = Color(0xFFF7F5FC),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFEFEBF9),
    fieldContainer = Color(0xFFFAF9FD),
    border = Color(0xFFD8D0EC),
    inputBorder = Color(0xFF988EB8),
    progressTrack = Color(0xFFE4DDF4),
    shadowColor = Color(0xFF1E1B4B),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    successBg = Color(0xFFF5F3FF),
    successBorder = Color(0xFFC4B5FD),
    successText = Color(0xFF5B21B6),
    isDark = false
)

val EmeraldNightPalette = AppPalette(
    primary = Color(0xFF047857),
    onPrimary = Color.White,
    primaryAccent = Color(0xFF34D399),
    primaryDeep = Color(0xFF022C22),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF042F21),
    secondaryAccent = Color(0xFF6EE7B7),
    tertiary = Color(0xFFFBBF24),
    heroGradientStart = Color(0xFF065F46),
    heroGradientEnd = Color(0xFF022C22),
    onHero = Color.White,
    amberBorder = Color(0xFF92400E),
    amberBackground = Color(0xFF2A1C09),
    amberText = Color(0xFFFDE68A),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFFA5B8AF),
    canvasBg = Color(0xFF0A120F),
    surface = Color(0xFF121F1A),
    surfaceSubtle = Color(0xFF1A2C25),
    fieldContainer = Color(0xFF162620),
    border = Color(0xFF2B453A),
    inputBorder = Color(0xFF4B7060),
    progressTrack = Color(0xFF21382F),
    shadowColor = Color.Black,
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0808),
    errorContainer = Color(0xFF451215),
    successBg = Color(0xFF0D2E22),
    successBorder = Color(0xFF1F6E50),
    successText = Color(0xFF6EE7B7),
    isDark = true
)

val RoyalNavyDarkPalette = AppPalette(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryAccent = Color(0xFF60A5FA),
    primaryDeep = Color(0xFF0B193D),
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF071936),
    secondaryAccent = Color(0xFF93C5FD),
    tertiary = Color(0xFFFBBF24),
    heroGradientStart = Color(0xFF1E40AF),
    heroGradientEnd = Color(0xFF0B193D),
    onHero = Color.White,
    amberBorder = Color(0xFF92400E),
    amberBackground = Color(0xFF2A1C0A),
    amberText = Color(0xFFFDE68A),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFFA3B3CA),
    canvasBg = Color(0xFF090E1A),
    surface = Color(0xFF111B2E),
    surfaceSubtle = Color(0xFF192742),
    fieldContainer = Color(0xFF152138),
    border = Color(0xFF293E63),
    inputBorder = Color(0xFF4C6796),
    progressTrack = Color(0xFF203152),
    shadowColor = Color.Black,
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0808),
    errorContainer = Color(0xFF451215),
    successBg = Color(0xFF0E2544),
    successBorder = Color(0xFF2563EB),
    successText = Color(0xFF93C5FD),
    isDark = true
)

val ObsidianGoldPalette = AppPalette(
    primary = Color(0xFFB45309),
    onPrimary = Color.White,
    primaryAccent = Color(0xFFFBBF24),
    primaryDeep = Color(0xFF451A03),
    secondary = Color(0xFFF59E0B),
    onSecondary = Color(0xFF1E1102),
    secondaryAccent = Color(0xFFFCD34D),
    tertiary = Color(0xFFFBBF24),
    heroGradientStart = Color(0xFF92400E),
    heroGradientEnd = Color(0xFF451A03),
    onHero = Color.White,
    amberBorder = Color(0xFF92400E),
    amberBackground = Color(0xFF2A1C0A),
    amberText = Color(0xFFFDE68A),
    textPrimary = Color(0xFFF8FAFC),
    textMuted = Color(0xFFAEBBCF),
    canvasBg = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    surfaceSubtle = Color(0xFF273449),
    fieldContainer = Color(0xFF192436),
    border = Color(0xFF384863),
    inputBorder = Color(0xFF5A6E8F),
    progressTrack = Color(0xFF334155),
    shadowColor = Color.Black,
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0808),
    errorContainer = Color(0xFF451215),
    successBg = Color(0xFF0E2F26),
    successBorder = Color(0xFF1E5D4B),
    successText = Color(0xFF6EE7B7),
    isDark = true
)

val ModernPlumDarkPalette = AppPalette(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryAccent = Color(0xFFB79DFE),
    primaryDeep = Color(0xFF2E1065),
    secondary = Color(0xFFA78BFA),
    onSecondary = Color(0xFF14082E),
    secondaryAccent = Color(0xFFC4B5FD),
    tertiary = Color(0xFFFBBF24),
    heroGradientStart = Color(0xFF5B21B6),
    heroGradientEnd = Color(0xFF2E1065),
    onHero = Color.White,
    amberBorder = Color(0xFF92400E),
    amberBackground = Color(0xFF2A1C0A),
    amberText = Color(0xFFFDE68A),
    textPrimary = Color(0xFFF5F3FF),
    textMuted = Color(0xFFB5B0C9),
    canvasBg = Color(0xFF0F0B1A),
    surface = Color(0xFF1A142B),
    surfaceSubtle = Color(0xFF251D3D),
    fieldContainer = Color(0xFF201936),
    border = Color(0xFF3A2E5E),
    inputBorder = Color(0xFF615194),
    progressTrack = Color(0xFF2D234A),
    shadowColor = Color.Black,
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0808),
    errorContainer = Color(0xFF451215),
    successBg = Color(0xFF1D1538),
    successBorder = Color(0xFF5B21B6),
    successText = Color(0xFFC4B5FD),
    isDark = true
)

fun paletteForPreset(preset: AppThemePreset, isDark: Boolean = false): AppPalette = when (preset) {
    AppThemePreset.EMERALD_ESTATE -> if (isDark) EmeraldNightPalette else EmeraldLightPalette
    AppThemePreset.ROYAL_NAVY -> if (isDark) RoyalNavyDarkPalette else RoyalNavyPalette
    AppThemePreset.EXECUTIVE_GOLD -> if (isDark) ObsidianGoldPalette else ExecutiveGoldPalette
    AppThemePreset.MODERN_PLUM -> if (isDark) ModernPlumDarkPalette else ModernPlumPalette
}

fun paletteFromDynamicColorScheme(scheme: ColorScheme, isDark: Boolean): AppPalette {
    val surface = scheme.surface
    val surfaceSubtle = scheme.surfaceVariant
    val amberBg = if (isDark) Color(0xFF2A1C0A) else Color(0xFFFFFBEB)
    val textPrimary = ensureMinContrast(scheme.onSurface, surface, minRatio = 7.0, preferLight = isDark)
    val mutedBase = ensureMinContrast(scheme.onSurfaceVariant, surface, minRatio = 4.6, preferLight = isDark)
    val textMuted = ensureMinContrast(mutedBase, surfaceSubtle, minRatio = 4.5, preferLight = isDark)

    val safePrimary = scheme.primary
    val safeOnPrimary = ensureMinContrast(
        pickBestForeground(safePrimary, scheme.onPrimary, Color(0xFF0B1118)),
        safePrimary,
        minRatio = 4.5
    )
    val safePrimaryAccent = ensureMinContrast(
        ensureMinContrast(scheme.primary, surface, minRatio = 4.5, preferLight = isDark),
        surfaceSubtle,
        minRatio = 4.5,
        preferLight = isDark
    )

    val safeSecondary = scheme.secondary
    val safeOnSecondary = ensureMinContrast(
        pickBestForeground(safeSecondary, scheme.onSecondary, Color(0xFF0B1118)),
        safeSecondary,
        minRatio = 4.5
    )
    val safeSecondaryAccent = ensureMinContrast(
        ensureMinContrast(scheme.secondary, surface, minRatio = 4.5, preferLight = isDark),
        surfaceSubtle,
        minRatio = 4.5,
        preferLight = isDark
    )

    val safeTertiary = ensureMinContrast(
        ensureMinContrast(scheme.tertiary, surface, minRatio = 4.5, preferLight = isDark),
        amberBg,
        minRatio = 4.5,
        preferLight = isDark
    )

    val deepBase = if (isDark) scheme.primaryContainer else scheme.onPrimaryContainer
    val heroStart = ensureMinContrast(
        if (isDark) lerp(scheme.primaryContainer, Color(0xFF080D12), 0.35f) else scheme.primary,
        Color.White,
        minRatio = 5.2,
        preferLight = false
    )
    val heroEnd = ensureMinContrast(
        lerp(deepBase, Color(0xFF070B10), 0.45f),
        Color.White,
        minRatio = 7.0,
        preferLight = false
    )

    val fieldBg = if (isDark) {
        lerp(surface, surfaceSubtle, 0.45f)
    } else {
        lerp(surface, surfaceSubtle, 0.25f)
    }

    val safeError = ensureMinContrast(
        ensureMinContrast(scheme.error, surface, minRatio = 4.5, preferLight = isDark),
        scheme.errorContainer,
        minRatio = 4.5,
        preferLight = isDark
    )
    val safeOnError = ensureMinContrast(
        pickBestForeground(safeError, scheme.onError, Color(0xFF2D0607)),
        safeError,
        minRatio = 4.5
    )

    return AppPalette(
        primary = safePrimary,
        onPrimary = safeOnPrimary,
        primaryAccent = safePrimaryAccent,
        primaryDeep = heroEnd,
        secondary = safeSecondary,
        onSecondary = safeOnSecondary,
        secondaryAccent = safeSecondaryAccent,
        tertiary = safeTertiary,
        heroGradientStart = heroStart,
        heroGradientEnd = heroEnd,
        onHero = Color.White,
        amberBorder = if (isDark) Color(0xFF92400E) else Color(0xFFF59E0B),
        amberBackground = amberBg,
        amberText = if (isDark) Color(0xFFFDE68A) else Color(0xFF78350F),
        textPrimary = textPrimary,
        textMuted = textMuted,
        canvasBg = scheme.background,
        surface = surface,
        surfaceSubtle = surfaceSubtle,
        fieldContainer = fieldBg,
        border = scheme.outlineVariant,
        inputBorder = scheme.outline,
        progressTrack = surfaceSubtle,
        shadowColor = if (isDark) Color.Black else Color(0xFF0F172A),
        error = safeError,
        onError = safeOnError,
        errorContainer = scheme.errorContainer,
        successBg = if (isDark) Color(0xFF0D2E22) else Color(0xFFECFDF5),
        successBorder = if (isDark) Color(0xFF1F6E50) else Color(0xFF6EE7B7),
        successText = if (isDark) Color(0xFF6EE7B7) else Color(0xFF065F46),
        isDark = isDark
    )
}

// Legacy static defaults kept for non-composable/fallback references
val PrimaryEmerald = EmeraldLightPalette.primary
val PrimaryDeep = EmeraldLightPalette.primaryDeep
val TertiaryAmber = EmeraldLightPalette.tertiary
val NeutralDark = EmeraldLightPalette.textPrimary
val SlateMuted = EmeraldLightPalette.textMuted
val CanvasBackground = EmeraldLightPalette.canvasBg
val SurfaceWhite = EmeraldLightPalette.surface
val BorderLight = EmeraldLightPalette.border
val ProgressTrack = EmeraldLightPalette.progressTrack
val ErrorRed = EmeraldLightPalette.error
val ErrorContainer = EmeraldLightPalette.errorContainer
val AmberBorder = EmeraldLightPalette.amberBorder
val AmberBackground = EmeraldLightPalette.amberBackground
val AmberTextDark = EmeraldLightPalette.amberText
val SuccessGreenBg = EmeraldLightPalette.successBg
val SuccessGreenBorder = EmeraldLightPalette.successBorder
val SuccessGreenText = EmeraldLightPalette.successText

data class PropertyCardThemeColors(
    val container: Color,
    val border: Color,
    val subtleSurface: Color,
    val accent: Color,
    val isCustom: Boolean
)

fun resolvePropertyCardColors(
    colorEnum: PropertyCardColor,
    palette: AppPalette
): PropertyCardThemeColors {
    if (colorEnum == PropertyCardColor.DEFAULT) {
        return PropertyCardThemeColors(
            container = palette.surface,
            border = palette.border,
            subtleSurface = palette.canvasBg,
            accent = palette.primaryAccent,
            isCustom = false
        )
    }
    val baseAccent = Color(colorEnum.hexColor)
    val containerAlpha = if (palette.isDark) 0.16f else 0.08f
    val subtleAlpha = if (palette.isDark) 0.10f else 0.05f
    val borderAlpha = if (palette.isDark) 0.44f else 0.34f
    val resolvedContainer = baseAccent.copy(alpha = containerAlpha).compositeOver(palette.surface)
    val initialAccent = if (palette.isDark) {
        baseAccent.copy(alpha = 0.72f).compositeOver(Color.White)
    } else {
        baseAccent.copy(alpha = 0.85f).compositeOver(Color(0xFF0F172A))
    }
    val accessibleAccent = ensureMinContrast(
        foreground = initialAccent,
        background = resolvedContainer,
        minRatio = 4.5,
        preferLight = palette.isDark
    )
    return PropertyCardThemeColors(
        container = resolvedContainer,
        border = baseAccent.copy(alpha = borderAlpha).compositeOver(palette.border),
        subtleSurface = baseAccent.copy(alpha = subtleAlpha).compositeOver(palette.canvasBg),
        accent = accessibleAccent,
        isCustom = true
    )
}
