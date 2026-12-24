package id.dosa.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class DosaExtendedColors(
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val heroOnSurface: Color,
    val heroMuted: Color,
    val heroBorder: Color,
    val heroDivider: Color,
    val heroIncome: Color,
    val heroExpense: Color,
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val neutral: Color,
    val hairline: Color,
    val chartPalette: List<Color>,
    val chartTransferFee: Color,
)

private val LightExtendedColors = DosaExtendedColors(
    heroGradientStart = Color(0xFFE3F6EC),
    heroGradientEnd = Color(0xFFBCE7D1),
    heroOnSurface = Color(0xFF0F291E),
    heroMuted = Color(0xFF274C3C),
    heroBorder = Color(0xFF8CC4A8),
    heroDivider = Color(0xFF9ACCB3),
    heroIncome = Color(0xFF0D5C38),
    heroExpense = Color(0xFFA31B1B),
    income = Color(0xFF146C43),
    expense = Color(0xFFB42318),
    transfer = Color(0xFF1D4ED8),
    neutral = Color(0xFF57534E),
    hairline = Color(0xFFE0DBD0),
    chartPalette = listOf(
        Color(0xFF26499E),
        Color(0xFFB84A27),
        Color(0xFF1D7A57),
        Color(0xFF9A6500),
        Color(0xFF6D438A),
        Color(0xFF0E747A),
    ),
    chartTransferFee = Color(0xFF5A6470),
)

private val DarkExtendedColors = DosaExtendedColors(
    heroGradientStart = Color(0xFF133126),
    heroGradientEnd = Color(0xFF1C4238),
    heroOnSurface = Color(0xFFF5F3EE),
    heroMuted = Color(0xFFC6DBD3),
    heroBorder = Color(0xFF2B5B4D),
    heroDivider = Color(0xFF2B5B4D),
    heroIncome = Color(0xFF6EE7A8),
    heroExpense = Color(0xFFFCA5A5),
    income = Color(0xFF5CE09B),
    expense = Color(0xFFFF857D),
    transfer = Color(0xFF8AB0FF),
    neutral = Color(0xFFB8B1A7),
    hairline = Color(0xFF2F2B27),
    chartPalette = listOf(
        Color(0xFF7AA7FF),
        Color(0xFFF28B66),
        Color(0xFF52D19C),
        Color(0xFFE8B349),
        Color(0xFFC495EB),
        Color(0xFF4EC8CE),
    ),
    chartTransferFee = Color(0xFF9EA8B3),
)

val LocalDosaColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF26499E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0E2252),
    secondary = Color(0xFF4A4652),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEAE6DD),
    onSecondaryContainer = Color(0xFF181715),
    background = Color(0xFFF5F3EE),
    onBackground = Color(0xFF181715),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181715),
    surfaceVariant = Color(0xFFEAE6DD),
    onSurfaceVariant = Color(0xFF57534E),
    outline = Color(0xFF8C867E),
    outlineVariant = Color(0xFFE0DBD0),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8AB0FF),
    onPrimary = Color(0xFF0B1733),
    primaryContainer = Color(0xFF1E3466),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFC9C3BA),
    onSecondary = Color(0xFF242129),
    secondaryContainer = Color(0xFF282522),
    onSecondaryContainer = Color(0xFFF3F1EC),
    background = Color(0xFF121110),
    onBackground = Color(0xFFF3F1EC),
    surface = Color(0xFF1C1A18),
    onSurface = Color(0xFFF3F1EC),
    surfaceVariant = Color(0xFF282522),
    onSurfaceVariant = Color(0xFFB8B1A7),
    outline = Color(0xFF7D776E),
    outlineVariant = Color(0xFF2F2B27),
    error = Color(0xFFFF857D),
    onError = Color(0xFF3D0C08),
)

private val DosaTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
)

private val DosaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun DosaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalDosaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DosaTypography,
            shapes = DosaShapes,
            content = content,
        )
    }
}
