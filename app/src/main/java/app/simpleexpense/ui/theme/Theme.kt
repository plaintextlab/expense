package app.simpleexpense.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color

// Base: black on white, white on black, greys for containers. The accent is laid over it in ExpenseTheme.
private val Light = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E6E6),
    onPrimaryContainer = Color.Black,
    secondary = Color(0xFF444444),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E0E0),
    onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF444444),
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFF0F0F0),
    onSurfaceVariant = Color(0xFF555555),
    surfaceContainer = Color(0xFFF4F4F4),
    surfaceContainerHigh = Color(0xFFEEEEEE),
    surfaceContainerHighest = Color(0xFFE8E8E8),
    inverseSurface = Color(0xFF222222),
    inverseOnSurface = Color.White,
    inversePrimary = Color.White,
    outline = Color(0xFF777777),
    outlineVariant = Color(0xFFCCCCCC),
    error = Color(0xFFB00020),
)

private val Dark = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF2A2A2A),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFBBBBBB),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF333333),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFBBBBBB),
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFAAAAAA),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF262626),
    inverseSurface = Color(0xFFE6E6E6),
    inverseOnSurface = Color.Black,
    inversePrimary = Color.Black,
    outline = Color(0xFF888888),
    outlineVariant = Color(0xFF3A3A3A),
    error = Color(0xFFFF6B6B),
)

/** Whether the phone can make Material colours from the wallpaper (Android 12 and up). */
val wallpaperColorsSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Wallpaper colours where the phone has them, otherwise the standard Material 3 colours. */
private fun materialScheme(context: Context, dark: Boolean): ColorScheme = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    dark -> darkColorScheme()
    else -> lightColorScheme()
}

@Composable
fun ExpenseTheme(content: @Composable () -> Unit) {
    val appearance = rememberAppearance()
    val a = appearance.accent
    val dark = isSystemInDarkTheme()
    // With the Material theme off, everything stays black, white and grey except the accent, which marks what you can act on
    // or what matters most. Plain keeps the original look.
    val scheme = if (appearance.materialTheme) {
        materialScheme(LocalContext.current, dark)
    } else if (dark) {
        Dark.copy(
            primary = a.dark, onPrimary = a.onDark,
            primaryContainer = a.darkContainer, onPrimaryContainer = a.onDarkContainer,
            secondaryContainer = a.darkContainer, onSecondaryContainer = a.onDarkContainer,
            inversePrimary = a.light,
        )
    } else {
        Light.copy(
            primary = a.light, onPrimary = Color.White,
            primaryContainer = a.lightContainer, onPrimaryContainer = a.onLightContainer,
            secondaryContainer = a.lightContainer, onSecondaryContainer = a.onLightContainer,
            inversePrimary = a.dark,
        )
    }
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * appearance.fontSize.scale)) {
        MaterialTheme(colorScheme = scheme) {
            // Without a Surface around the app, text with no colour of its own would be black, even in dark mode.
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
        }
    }
}
