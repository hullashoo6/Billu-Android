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
    secondary = Leaf, onSecondary = Color.White, background = Color(0xFFFFF8F1), surface = Color(0xFFFFF8F1),
    surfaceVariant = Color(0xFFF5E6DA), onSurface = Color(0xFF221A15), onSurfaceVariant = Color(0xFF52443C), error = Color(0xFFB3261E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB693), onPrimary = Color(0xFF561F00), primaryContainer = Color(0xFF7A3000),
    secondary = Color(0xFF94D5A0), background = Color(0xFF1A120D), surface = Color(0xFF1A120D), surfaceVariant = Color(0xFF52443C),
)

/** Larger than Material defaults: Devanagari needs room for matras, and many users have low vision. */
private val HindiType = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 19.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 19.sp, lineHeight = 30.sp),
    bodyMedium = TextStyle(fontSize = 17.sp, lineHeight = 27.sp),
    labelLarge = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
)

@Composable
fun SahayakTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = HindiType, content = content)
}
