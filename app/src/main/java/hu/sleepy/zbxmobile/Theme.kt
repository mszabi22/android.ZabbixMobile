package hu.sleepy.zbxmobile

import android.app.Activity
import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Az alkalmazás alapszíne: ez uralja a sötét témát. */
val ZbxBlue = Color(0xFF2C3D57)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFBBD3FF), onPrimary = Color(0xFF0B2447),
    primaryContainer = Color(0xFF3D5A85), onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFB8C8E0), onSecondary = Color(0xFF223148),
    secondaryContainer = Color(0xFF455B7C), onSecondaryContainer = Color(0xFFD8E4F5),
    tertiary = Color(0xFFC9BEF0), onTertiary = Color(0xFF2F2752),
    tertiaryContainer = Color(0xFF473F6B), onTertiaryContainer = Color(0xFFE6DEFF),
    background = ZbxBlue, onBackground = Color(0xFFE6ECF5),
    surface = ZbxBlue, onSurface = Color(0xFFE6ECF5),
    surfaceVariant = Color(0xFF3C4F6D), onSurfaceVariant = Color(0xFFBCC8DA),
    outline = Color(0xFF8696B0), outlineVariant = Color(0xFF4A5D7B),
    surfaceContainerLowest = Color(0xFF25344D), surfaceContainerLow = Color(0xFF2A3A54),
    surfaceContainer = Color(0xFF32445F), surfaceContainerHigh = Color(0xFF384B69),
    surfaceContainerHighest = Color(0xFF3F5373),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6)
)

private val LightScheme = lightColorScheme(
    primary = ZbxBlue, onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3FF), onPrimaryContainer = Color(0xFF0F1F38),
    secondary = Color(0xFF4A5F80), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE5F5), onSecondaryContainer = Color(0xFF16253D),
    background = Color(0xFFF7F9FC), onBackground = Color(0xFF1A1C20),
    surface = Color(0xFFF7F9FC), onSurface = Color(0xFF1A1C20),
    surfaceVariant = Color(0xFFE1E7F0), onSurfaceVariant = Color(0xFF424B5A),
    outline = Color(0xFF74839B), outlineVariant = Color(0xFFC3CCDA),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F4F9),
    surfaceContainer = Color(0xFFEBEFF6), surfaceContainerHigh = Color(0xFFE5EAF2),
    surfaceContainerHighest = Color(0xFFDFE5EE)
)

@Suppress("DEPRECATION")
private fun colorBars(w: Window, s: ColorScheme) {
    w.statusBarColor = s.background.toArgb()
    w.navigationBarColor = s.surfaceContainer.toArgb()
}

/** mode: 0 = rendszer, 1 = világos, 2 = sötét */
@Composable
fun ZbxTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val scheme = if (dark) DarkScheme else LightScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window ?: return@SideEffect
            colorBars(w, scheme)
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Sötét-e az aktuális felület (a témaválasztástól függetlenül, a tényleges háttér alapján). */
@Composable
fun isDarkUi(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** Súlyosság szerint árnyalt kártyaháttér, mindkét témában olvasható szöveggel. */
@Composable
fun sevCardColor(severity: Int): Color {
    val surface = MaterialTheme.colorScheme.surface
    return if (isDarkUi()) sevColor(severity).copy(alpha = 0.2f).compositeOver(surface)
    else sevColor(severity).copy(alpha = 0.25f).compositeOver(Color.White)
}
