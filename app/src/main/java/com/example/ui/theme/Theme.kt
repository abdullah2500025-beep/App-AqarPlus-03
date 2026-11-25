package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.local.DEFAULT_APP_FONT_SCALE
import com.example.data.local.normalizeAppFontScale
import java.util.Locale

enum class ThemeMode(val arabicLabel: String, val englishLabel: String) {
    LIGHT("نهاري", "Light"),
    DARK("ليلي", "Dark"),
    SYSTEM("تلقائي", "System");

    companion object {
        fun fromKey(key: String): ThemeMode = entries.find { it.name == key } ?: LIGHT
    }
}

@Immutable
data class ThemeState(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val useDynamicColor: Boolean = false,
    val themePreset: AppThemePreset = AppThemePreset.EMERALD_ESTATE,
    val isDark: Boolean = false,
    val supportsDynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
)

@Immutable
data class ThemeController(
    val state: ThemeState,
    val setThemeMode: (ThemeMode) -> Unit,
    val setUseDynamicColor: (Boolean) -> Unit,
    val setThemePreset: (AppThemePreset) -> Unit,
    val toggleLightDark: () -> Unit
)

val LocalAppPalette = staticCompositionLocalOf { EmeraldLightPalette }
val LocalAppLanguage = staticCompositionLocalOf { "ar" }
val LocalFontScale = staticCompositionLocalOf { DEFAULT_APP_FONT_SCALE }
val LocalThemeController = staticCompositionLocalOf {
    ThemeController(
        state = ThemeState(),
        setThemeMode = {},
        setUseDynamicColor = {},
        setThemePreset = {},
        toggleLightDark = {}
    )
}

object AppColors {
    val current: AppPalette
        @Composable get() = LocalAppPalette.current
}

val EmeraldShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ThemeProvider(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    useDynamicColor: Boolean = false,
    themePreset: AppThemePreset = AppThemePreset.EMERALD_ESTATE,
    languageCode: String = "ar",
    appFontKey: String = "CAIRO",
    customFontPath: String = "",
    fontScale: Float = DEFAULT_APP_FONT_SCALE,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onDynamicColorChange: (Boolean) -> Unit = {},
    onPresetChange: (AppThemePreset) -> Unit = {},
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val resolvedDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val context = LocalContext.current

    val colorScheme = if (useDynamicColor && dynamicAvailable) {
        if (resolvedDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val presetPalette = paletteForPreset(themePreset, resolvedDark)
        if (resolvedDark) {
            darkColorScheme(
                primary = presetPalette.primary,
                onPrimary = presetPalette.onPrimary,
                primaryContainer = presetPalette.heroGradientEnd,
                onPrimaryContainer = presetPalette.onHero,
                secondary = presetPalette.secondary,
                onSecondary = presetPalette.onSecondary,
                secondaryContainer = presetPalette.surfaceSubtle,
                onSecondaryContainer = presetPalette.textPrimary,
                tertiary = presetPalette.tertiary,
                onTertiary = Color(0xFF2A1800),
                tertiaryContainer = presetPalette.amberBackground,
                onTertiaryContainer = presetPalette.amberText,
                background = presetPalette.canvasBg,
                onBackground = presetPalette.textPrimary,
                surface = presetPalette.surface,
                onSurface = presetPalette.textPrimary,
                surfaceVariant = presetPalette.surfaceSubtle,
                onSurfaceVariant = presetPalette.textMuted,
                outline = presetPalette.inputBorder,
                outlineVariant = presetPalette.border,
                error = presetPalette.error,
                onError = presetPalette.onError,
                errorContainer = presetPalette.errorContainer,
                onErrorContainer = Color(0xFFFFDAD6)
            )
        } else {
            lightColorScheme(
                primary = presetPalette.primary,
                onPrimary = presetPalette.onPrimary,
                primaryContainer = presetPalette.heroGradientEnd,
                onPrimaryContainer = presetPalette.onHero,
                secondary = presetPalette.secondary,
                onSecondary = presetPalette.onSecondary,
                secondaryContainer = presetPalette.surfaceSubtle,
                onSecondaryContainer = presetPalette.textPrimary,
                tertiary = presetPalette.tertiary,
                onTertiary = Color.White,
                tertiaryContainer = presetPalette.amberBackground,
                onTertiaryContainer = presetPalette.amberText,
                background = presetPalette.canvasBg,
                onBackground = presetPalette.textPrimary,
                surface = presetPalette.surface,
                onSurface = presetPalette.textPrimary,
                surfaceVariant = presetPalette.surfaceSubtle,
                onSurfaceVariant = presetPalette.textMuted,
                outline = presetPalette.inputBorder,
                outlineVariant = presetPalette.border,
                error = presetPalette.error,
                onError = presetPalette.onError,
                errorContainer = presetPalette.errorContainer,
                onErrorContainer = Color(0xFF93000A)
            )
        }
    }

    val palette = if (useDynamicColor && dynamicAvailable) {
        paletteFromDynamicColorScheme(colorScheme, resolvedDark)
    } else {
        paletteForPreset(themePreset, resolvedDark)
    }

    val controller = ThemeController(
        state = ThemeState(
            themeMode = themeMode,
            useDynamicColor = useDynamicColor,
            themePreset = themePreset,
            isDark = resolvedDark,
            supportsDynamicColor = dynamicAvailable
        ),
        setThemeMode = onThemeModeChange,
        setUseDynamicColor = onDynamicColorChange,
        setThemePreset = onPresetChange,
        toggleLightDark = {
            onThemeModeChange(if (resolvedDark) ThemeMode.LIGHT else ThemeMode.DARK)
        }
    )

    val view = LocalView.current
    SideEffect {
        Locale.setDefault(if (languageCode == "en") Locale.ENGLISH else Locale("ar"))
        if (!view.isInEditMode) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !resolvedDark
                insetsController.isAppearanceLightNavigationBars = !resolvedDark
            }
        }
    }

    val layoutDirection = if (languageCode == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
    val normalizedFontScale = normalizeAppFontScale(fontScale)
    val resolvedTypography = remember(appFontKey, customFontPath, normalizedFontScale, languageCode) {
        typographyForAppFont(
            appFontKey = appFontKey,
            customFontPath = customFontPath,
            fontScale = normalizedFontScale,
            languageCode = languageCode
        )
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalAppPalette provides palette,
        LocalAppLanguage provides languageCode,
        LocalFontScale provides normalizedFontScale,
        LocalThemeController provides controller
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = resolvedTypography,
            shapes = EmeraldShapes,
            content = content
        )
    }
}

@Composable
fun EmeraldEstateTheme(
    themePreset: AppThemePreset = AppThemePreset.EMERALD_ESTATE,
    themeMode: ThemeMode = ThemeMode.LIGHT,
    useDynamicColor: Boolean = false,
    languageCode: String = "ar",
    appFontKey: String = "CAIRO",
    customFontPath: String = "",
    fontScale: Float = DEFAULT_APP_FONT_SCALE,
    content: @Composable () -> Unit
) {
    ThemeProvider(
        themeMode = themeMode,
        useDynamicColor = useDynamicColor,
        themePreset = themePreset,
        languageCode = languageCode,
        appFontKey = appFontKey,
        customFontPath = customFontPath,
        fontScale = fontScale,
        content = content
    )
}
