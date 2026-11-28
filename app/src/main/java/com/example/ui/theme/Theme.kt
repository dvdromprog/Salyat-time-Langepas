package com.example.ui.theme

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = GoldPrimaryDark,
    onPrimary = OnGoldDark,
    primaryContainer = GoldContainerDark,
    onPrimaryContainer = OnGoldContainerDark,
    secondary = EmeraldSecondaryDark,
    onSecondary = OnEmeraldDark,
    secondaryContainer = EmeraldContainerDark,
    onSecondaryContainer = OnEmeraldContainerDark,
    tertiary = SkyTealTertiaryDark,
    onTertiary = OnSkyTealDark,
    tertiaryContainer = SkyTealContainerDark,
    onTertiaryContainer = OnSkyTealContainerDark,
    background = ObsidianBackgroundDark,
    onBackground = ObsidianOnBackgroundDark,
    surface = ObsidianSurfaceDark,
    onSurface = ObsidianOnBackgroundDark,
    surfaceVariant = ObsidianSurfaceVariantDark,
    onSurfaceVariant = ObsidianOnSurfaceVariantDark,
    surfaceContainer = ObsidianSurfaceContainerDark,
    surfaceContainerHigh = ObsidianSurfaceContainerHighDark,
    outline = ObsidianOutlineDark,
    outlineVariant = ObsidianOutlineVariantDark,
    error = ErrorRedDark
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = OnEmeraldLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = GoldSecondaryLight,
    onSecondary = OnGoldLight,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = OnGoldContainerLight,
    tertiary = SlateTealTertiaryLight,
    onTertiary = OnSlateTealLight,
    tertiaryContainer = SlateTealContainerLight,
    onTertiaryContainer = OnSlateTealContainerLight,
    background = ParchmentBackgroundLight,
    onBackground = ParchmentOnBackgroundLight,
    surface = ParchmentSurfaceLight,
    onSurface = ParchmentOnBackgroundLight,
    surfaceVariant = ParchmentSurfaceVariantLight,
    onSurfaceVariant = ParchmentOnSurfaceVariantLight,
    surfaceContainer = ParchmentSurfaceContainerLight,
    surfaceContainerHigh = ParchmentSurfaceContainerHighLight,
    outline = ParchmentOutlineLight,
    outlineVariant = ParchmentOutlineVariantLight,
    error = ErrorRedLight
)

val MihrabShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MihrabTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MihrabTypography,
        shapes = MihrabShapes,
        content = content
    )
}
