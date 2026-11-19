package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.example.data.local.PropertyCardColor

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
    val primaryDeep: Color,
    val secondary: Color,
    val tertiary: Color,
    val amberBorder: Color,
    val amberBackground: Color,
    val amberText: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val canvasBg: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val border: Color,
    val progressTrack: Color,
    val error: Color,
    val errorContainer: Color,
    val successBg: Color,
    val successBorder: Color,
    val successText: Color,
    val isDark: Boolean
)

val EmeraldLightPalette = AppPalette(
    primary = Color(0xFF146342),
    onPrimary = Color.White,
    primaryDeep = Color(0xFF004A2E),
    secondary = Color(0xFF1B7A52),
    tertiary = Color(0xFFD97706),
    amberBorder = Color(0xFFFDE68A),
    amberBackground = Color(0xFFFFFBEB),
    amberText = Color(0xFF92400E),
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF64748B),
    canvasBg = Color(0xFFF8F9FA),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF1F5F9),
    border = Color(0xFFE2E8F0),
    progressTrack = Color(0xFFF1F5F9),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    successBg = Color(0xFFECFDF5),
    successBorder = Color(0xFFA7F3D0),
    successText = Color(0xFF065F46),
    isDark = false
)

val RoyalNavyPalette = AppPalette(
    primary = Color(0xFF1E3A8A),
    onPrimary = Color.White,
    primaryDeep = Color(0xFF0F172A),
    secondary = Color(0xFF2563EB),
    tertiary = Color(0xFFD97706),
    amberBorder = Color(0xFFFDE68A),
    amberBackground = Color(0xFFFFFBEB),
    amberText = Color(0xFF92400E),
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF64748B),
    canvasBg = Color(0xFFF4F7FB),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFEFF4FA),
    border = Color(0xFFE2E8F0),
    progressTrack = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    successBg = Color(0xFFEFF6FF),
    successBorder = Color(0xFFBFDBFE),
    successText = Color(0xFF1E40AF),
    isDark = false
)

val ExecutiveGoldPalette = AppPalette(
    primary = Color(0xFF854D0E),
    onPrimary = Color.White,
    primaryDeep = Color(0xFF451A03),
    secondary = Color(0xFFA16207),
    tertiary = Color(0xFFD97706),
    amberBorder = Color(0xFFFCD34D),
    amberBackground = Color(0xFFFEF3C7),
    amberText = Color(0xFF78350F),
    textPrimary = Color(0xFF1C1917),
    textMuted = Color(0xFF78716C),
    canvasBg = Color(0xFFFAF8F5),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF5F2EC),
    border = Color(0xFFE7E2D8),
    progressTrack = Color(0xFFE7E2D8),
    error = Color(0xFFB91C1C),
    errorContainer = Color(0xFFFEE2E2),
    successBg = Color(0xFFECFDF5),
    successBorder = Color(0xFFA7F3D0),
    successText = Color(0xFF065F46),
    isDark = false
)

val ModernPlumPalette = AppPalette(
    primary = Color(0xFF5B21B6),
    onPrimary = Color.White,
    primaryDeep = Color(0xFF2E1065),
    secondary = Color(0xFF7C3AED),
    tertiary = Color(0xFFD97706),
    amberBorder = Color(0xFFFDE68A),
    amberBackground = Color(0xFFFFFBEB),
    amberText = Color(0xFF92400E),
    textPrimary = Color(0xFF1E1B4B),
    textMuted = Color(0xFF6B7280),
    canvasBg = Color(0xFFF8F7FC),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF3F0FA),
    border = Color(0xFFE5E1F2),
    progressTrack = Color(0xFFE5E1F2),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    successBg = Color(0xFFF5F3FF),
    successBorder = Color(0xFFDDD6FE),
    successText = Color(0xFF5B21B6),
    isDark = false
)

val EmeraldNightPalette = AppPalette(
    primary = Color(0xFF059669),
    onPrimary = Color.White,
    primaryDeep = Color(0xFF022C22),
    secondary = Color(0xFF34D399),
    tertiary = Color(0xFFFBBF24),
    amberBorder = Color(0xFF78350F),
    amberBackground = Color(0xFF2B1D0B),
    amberText = Color(0xFFFDE68A),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    canvasBg = Color(0xFF0B1310),
    surface = Color(0xFF13201B),
    surfaceSubtle = Color(0xFF1A2B24),
    border = Color(0xFF263E34),
    progressTrack = Color(0xFF1F352C),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF451215),
    successBg = Color(0xFF0D2E22),
    successBorder = Color(0xFF1B5E45),
    successText = Color(0xFF6EE7B7),
    isDark = true
)

val RoyalNavyDarkPalette = AppPalette(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryDeep = Color(0xFF0B193D),
    secondary = Color(0xFF60A5FA),
    tertiary = Color(0xFFFBBF24),
    amberBorder = Color(0xFF78350F),
    amberBackground = Color(0xFF2A1C0A),
    amberText = Color(0xFFFDE68A),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    canvasBg = Color(0xFF090E1A),
    surface = Color(0xFF111B2E),
    surfaceSubtle = Color(0xFF192742),
    border = Color(0xFF243658),
    progressTrack = Color(0xFF1E2E4A),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF451215),
    successBg = Color(0xFF0E2544),
    successBorder = Color(0xFF1E40AF),
    successText = Color(0xFF93C5FD),
    isDark = true
)

val ObsidianGoldPalette = AppPalette(
    primary = Color(0xFFB45309),
    onPrimary = Color.White,
    primaryDeep = Color(0xFF451A03),
    secondary = Color(0xFFF59E0B),
    tertiary = Color(0xFFFBBF24),
    amberBorder = Color(0xFF78350F),
    amberBackground = Color(0xFF2A1C0A),
    amberText = Color(0xFFFDE68A),
    textPrimary = Color(0xFFF8FAFC),
    textMuted = Color(0xFF94A3B8),
    canvasBg = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    surfaceSubtle = Color(0xFF273449),
    border = Color(0xFF334155),
    progressTrack = Color(0xFF334155),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF451215),
    successBg = Color(0xFF0E2F26),
    successBorder = Color(0xFF1E5D4B),
    successText = Color(0xFF6EE7B7),
    isDark = true
)

val ModernPlumDarkPalette = AppPalette(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryDeep = Color(0xFF2E1065),
    secondary = Color(0xFFA78BFA),
    tertiary = Color(0xFFFBBF24),
    amberBorder = Color(0xFF78350F),
    amberBackground = Color(0xFF2A1C0A),
    amberText = Color(0xFFFDE68A),
    textPrimary = Color(0xFFF5F3FF),
    textMuted = Color(0xFFA1A1AA),
    canvasBg = Color(0xFF0F0B1A),
    surface = Color(0xFF1A142B),
    surfaceSubtle = Color(0xFF241C3B),
    border = Color(0xFF342954),
    progressTrack = Color(0xFF2A2044),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF451215),
    successBg = Color(0xFF1D1538),
    successBorder = Color(0xFF4C1D95),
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
    val deep = if (isDark) scheme.surfaceContainerHighest else scheme.onPrimaryContainer
    return AppPalette(
        primary = scheme.primary,
        onPrimary = scheme.onPrimary,
        primaryDeep = deep,
        secondary = scheme.secondary,
        tertiary = scheme.tertiary,
        amberBorder = if (isDark) Color(0xFF78350F) else Color(0xFFFDE68A),
        amberBackground = if (isDark) Color(0xFF2A1C0A) else Color(0xFFFFFBEB),
        amberText = if (isDark) Color(0xFFFDE68A) else Color(0xFF92400E),
        textPrimary = scheme.onSurface,
        textMuted = scheme.onSurfaceVariant,
        canvasBg = scheme.background,
        surface = scheme.surface,
        surfaceSubtle = scheme.surfaceVariant,
        border = scheme.outlineVariant,
        progressTrack = scheme.surfaceVariant,
        error = scheme.error,
        errorContainer = scheme.errorContainer,
        successBg = if (isDark) Color(0xFF0D2E22) else Color(0xFFECFDF5),
        successBorder = if (isDark) Color(0xFF1B5E45) else Color(0xFFA7F3D0),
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
            accent = palette.primary,
            isCustom = false
        )
    }
    val baseAccent = Color(colorEnum.hexColor)
    val containerAlpha = if (palette.isDark) 0.16f else 0.09f
    val subtleAlpha = if (palette.isDark) 0.10f else 0.05f
    val borderAlpha = if (palette.isDark) 0.44f else 0.34f
    val accentColor = if (palette.isDark) {
        baseAccent.copy(alpha = 0.72f).compositeOver(Color.White)
    } else {
        baseAccent.copy(alpha = 0.85f).compositeOver(Color(0xFF0F172A))
    }
    return PropertyCardThemeColors(
        container = baseAccent.copy(alpha = containerAlpha).compositeOver(palette.surface),
        border = baseAccent.copy(alpha = borderAlpha).compositeOver(palette.border),
        subtleSurface = baseAccent.copy(alpha = subtleAlpha).compositeOver(palette.canvasBg),
        accent = accentColor,
        isCustom = true
    )
}

