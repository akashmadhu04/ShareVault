package com.sharevault.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.sharevault.app.data.model.ThemeMode

val SvMint = Color(0xFF00E5B8)
val SvViolet = Color(0xFF8E7FFF)
val SvPink = Color(0xFFFF6B9D)
val SvAmber = Color(0xFFFFB84D)
val SvBgDark = Color(0xFF0A0E14)
val SvSurfaceDark = Color(0xFF121822)
val SvCardDark = Color(0xFF18212E)
val SvCardElevatedDark = Color(0xFF202C3E)

private val DarkColors = darkColorScheme(
    primary = SvMint,
    onPrimary = Color(0xFF00241B),
    primaryContainer = Color(0xFF004738),
    onPrimaryContainer = Color(0xFF87FFE2),
    secondary = SvViolet,
    onSecondary = Color(0xFF171042),
    secondaryContainer = Color(0xFF2F2666),
    onSecondaryContainer = Color(0xFFE0DCFF),
    tertiary = SvPink,
    background = SvBgDark,
    onBackground = Color(0xFFEBF1F8),
    surface = SvSurfaceDark,
    onSurface = Color(0xFFEBF1F8),
    surfaceVariant = SvCardDark,
    onSurfaceVariant = Color(0xFF9EB0C7),
    surfaceContainerLowest = SvBgDark,
    surfaceContainerLow = SvSurfaceDark,
    surfaceContainer = SvCardDark,
    surfaceContainerHigh = SvCardElevatedDark,
    surfaceContainerHighest = Color(0xFF27364B),
    outline = Color(0xFF33445C),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF008F72),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBDF7E8),
    onPrimaryContainer = Color(0xFF003328),
    secondary = Color(0xFF5B4BDB),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5E0FF),
    onSecondaryContainer = Color(0xFF1B1054),
    tertiary = Color(0xFFD63B74),
    background = Color(0xFFF5F7FB),
    onBackground = Color(0xFF0E1520),
    surface = Color.White,
    onSurface = Color(0xFF0E1520),
    surfaceVariant = Color(0xFFEAF0F7),
    onSurfaceVariant = Color(0xFF4A5B73),
    outline = Color(0xFFC5D0DE),
)

@Composable
fun ShareVaultTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
