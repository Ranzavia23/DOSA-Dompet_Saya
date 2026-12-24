package id.dosa.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

@Immutable
data class DosaSemanticColors(
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val neutral: Color,
)

private val LightSemanticColors = DosaSemanticColors(
    income = Color(0xFF15803D),
    expense = Color(0xFFB91C1C),
    transfer = Color(0xFF1D4ED8),
    neutral = Color(0xFF475569),
)

private val DarkSemanticColors = DosaSemanticColors(
    income = Color(0xFF4ADE80),
    expense = Color(0xFFF87171),
    transfer = Color(0xFF60A5FA),
    neutral = Color(0xFFCBD5E1),
)

val LocalDosaColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F6B5B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB7F0E2),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4A635D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCE8E0),
    onSecondaryContainer = Color(0xFF06201B),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF171D1B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171D1B),
    surfaceVariant = Color(0xFFE3ECE9),
    onSurfaceVariant = Color(0xFF3F4946),
    error = Color(0xFFB91C1C),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CD7C3),
    onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF005144),
    onPrimaryContainer = Color(0xFFB7F0E2),
    secondary = Color(0xFFB1CCC4),
    onSecondary = Color(0xFF1C352F),
    secondaryContainer = Color(0xFF334B45),
    onSecondaryContainer = Color(0xFFCCE8E0),
    background = Color(0xFF101513),
    onBackground = Color(0xFFE1E6E4),
    surface = Color(0xFF171D1B),
    onSurface = Color(0xFFE1E6E4),
    surfaceVariant = Color(0xFF28322F),
    onSurfaceVariant = Color(0xFFBEC9C5),
    error = Color(0xFFF87171),
)

@Composable
fun DosaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalDosaColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
