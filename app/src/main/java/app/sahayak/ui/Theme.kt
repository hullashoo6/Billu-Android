package app.sahayak.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Saffron = Color(0xFFB4531F)
val Leaf = Color(0xFF2E6B3A)

private val Light = lightColorScheme(
    primary = Saffron, onPrimary = Color.White, primaryContainer = Color(0xFFFFDBCB), onPrimaryContainer = Color(0xFF3A1100),
    secondary = Leaf, onSecondary = Color.White, secondaryContainer = Color(0xFFFFE3D3), onSecondaryContainer = Color(0xFF3A1100),
    tertiary = Color(0xFF8A5A00), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFDEA6), onTertiaryContainer = Color(0xFF2B1700),
    background = Color(0xFFFFF8F1), onBackground = Color(0xFF221A15), surface = Color(0xFFFFF8F1), onSurface = Color(0xFF221A15),
    surfaceVariant = Color(0xFFF5E6DA), onSurfaceVariant = Color(0xFF52443C), surfaceTint = Saffron,
    outline = Color(0xFF85736A), outlineVariant = Color(0xFFD8C2B6),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF1E7), surfaceContainer = Color(0xFFFCEBDF),
    surfaceContainerHigh = Color(0xFFF6E5D9), surfaceContainerHighest = Color(0xFFF0DFD3),
    inverseSurface = Color(0xFF382E29), inverseOnSurface = Color(0xFFFFEDE4), error = Color(0xFFB3261E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB693), onPrimary = Color(0xFF561F00), primaryContainer = Color(0xFF7A3000), onPrimaryContainer = Color(0xFFFFDBCB),
    secondary = Color(0xFF94D5A0), onSecondary = Color(0xFF00391A), secondaryContainer = Color(0xFF5C4032), onSecondaryContainer = Color(0xFFFFDBCB),
    tertiary = Color(0xFFF5BD6F), onTertiary = Color(0xFF452B00), tertiaryContainer = Color(0xFF624000), onTertiaryContainer = Color(0xFFFFDEA6),
    background = Color(0xFF1A120D), onBackground = Color(0xFFF0DFD7), surface = Color(0xFF1A120D), onSurface = Color(0xFFF0DFD7),
    surfaceVariant = Color(0xFF52443C), onSurfaceVariant = Color(0xFFD8C2B6), surfaceTint = Color(0xFFFFB693),
    outline = Color(0xFFA08D83), outlineVariant = Color(0xFF52443C),
    surfaceContainerLowest = Color(0xFF140D08), surfaceContainerLow = Color(0xFF221A15), surfaceContainer = Color(0xFF271E19),
    surfaceContainerHigh = Color(0xFF322823), surfaceContainerHighest = Color(0xFF3D332D),
)

/** Larger than Material defaults: Devanagari needs room for matras, and many users have low vision. */
private val HindiType = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 19.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 19.sp, lineHeight = 30.sp),
    bodyMedium = TextStyle(fontSize = 17.sp, lineHeight = 27.sp),
    labelLarge = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    bodySmall = TextStyle(fontSize = 15.sp, lineHeight = 23.sp),
    labelMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    labelSmall = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
)

@Composable
fun SahayakTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = HindiType, content = content)
}
