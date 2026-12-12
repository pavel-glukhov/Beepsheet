package app.beepsheet.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF0E7A61),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFE3),
    onPrimaryContainer = Color(0xFF00382B),
    secondary = Color(0xFF4A635A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE8E2),
    onSecondaryContainer = Color(0xFF1F2F29),
    tertiary = Color(0xFF3B6380),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6E9F8),
    onTertiaryContainer = Color(0xFF0E2A3D),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF4F7F5),
    onBackground = Color(0xFF181D1B),
    surface = Color(0xFFF4F7F5),
    onSurface = Color(0xFF181D1B),
    surfaceVariant = Color(0xFFE1E8E4),
    onSurfaceVariant = Color(0xFF56615C),
    outline = Color(0xFF8A9590),
    outlineVariant = Color(0xFFD9E1DC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF3F1),
    surfaceContainer = Color(0xFFE9EEEB),
    surfaceContainerHigh = Color(0xFFE3E9E6),
    surfaceContainerHighest = Color(0xFFDDE4E0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FD8B5),
    onPrimary = Color(0xFF00382B),
    primaryContainer = Color(0xFF00513F),
    onPrimaryContainer = Color(0xFF8EF5D0),
    secondary = Color(0xFFB1CCC1),
    onSecondary = Color(0xFF1D352D),
    secondaryContainer = Color(0xFF33493F),
    onSecondaryContainer = Color(0xFFCDE8DC),
    tertiary = Color(0xFFA3CBEB),
    onTertiary = Color(0xFF02344F),
    tertiaryContainer = Color(0xFF214B67),
    onTertiaryContainer = Color(0xFFCBE6FF),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1412),
    onBackground = Color(0xFFDEE4E0),
    surface = Color(0xFF0F1412),
    onSurface = Color(0xFFDEE4E0),
    surfaceVariant = Color(0xFF3F4945),
    onSurfaceVariant = Color(0xFFAEB9B3),
    outline = Color(0xFF7D8883),
    outlineVariant = Color(0xFF2E3633),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF161C19),
    surfaceContainer = Color(0xFF1A201D),
    surfaceContainerHigh = Color(0xFF242A27),
    surfaceContainerHighest = Color(0xFF2F3532),
)

/** Denser type scale than Material defaults: this is a working tool, not a reading app. */
private val base = Typography()
private val CompactTypography = Typography(
    headlineSmall = base.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = base.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = base.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = base.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = base.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Tabular figures for codes and numbers in the table. */
val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

/** Light/dark follows the system; one consistent brand palette on every device. */
@Composable
fun BeepsheetTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = CompactTypography,
        shapes = AppShapes,
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp, content = content)
    }
}
