package app.cuelens.core

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cuelens.domain.Appearance

object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

object Motion {
    const val QUICK = 150
    const val STANDARD = 220
}

private val light = lightColorScheme(
    background = Color(0xFFF7F7F5), onBackground = Color(0xFF161719),
    surface = Color.White, onSurface = Color(0xFF161719),
    onSurfaceVariant = Color(0xFF62666D), outlineVariant = Color(0xFFE2E3E5),
    primary = Color(0xFFB52C35), onPrimary = Color.White,
)

private val dark = darkColorScheme(
    background = Color(0xFF101112), onBackground = Color(0xFFF5F5F3),
    surface = Color(0xFF1C1E20), onSurface = Color(0xFFF5F5F3),
    onSurfaceVariant = Color(0xFFA6AAB0), outlineVariant = Color(0xFF34363A),
    primary = Color(0xFFFF8588), onPrimary = Color(0xFF301011),
)

private val type = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
)

private val shapes = Shapes(
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun Appearance.isDark() = this == Appearance.Dark || (this == Appearance.System && isSystemInDarkTheme())

@Composable
fun CueTheme(isDark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isDark) dark else light,
        typography = type,
        shapes = shapes,
        content = content,
    )
}
