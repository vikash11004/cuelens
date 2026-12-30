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
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cuelens.domain.Appearance
import androidx.compose.ui.text.font.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import app.cuelens.R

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
    background = Color(0xFFF0F3FF), onBackground = Color(0xFF111530),
    surface = Color(0xFFFCFCFF), onSurface = Color(0xFF111530),
    surfaceContainer = Color(0xFFF3F4FF), surfaceContainerHigh = Color(0xFFEEF0FF),
    surfaceContainerHighest = Color(0xFFE7EAFB), surfaceVariant = Color(0xFFE7EAFB),
    onSurfaceVariant = Color(0xFF515875), outlineVariant = Color(0xFFD7DAEB),
    primary = Color(0xFF4543CD), onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E4FF), onPrimaryContainer = Color(0xFF2E2B9D),
    secondaryContainer = Color(0xFFDFE5FF), onSecondaryContainer = Color(0xFF222A88),
    secondary = Color(0xFF485590), surfaceTint = Color(0xFF5956EC)
)

private val dark = darkColorScheme(
    background = Color(0xFF0B0D19), onBackground = Color(0xFFF5F6FF),
    surface = Color(0xFF1A1D31), onSurface = Color(0xFFF5F6FF),
    surfaceContainer = Color(0xFF1D2134), surfaceContainerHigh = Color(0xFF25293D),
    surfaceContainerHighest = Color(0xFF31344D), surfaceVariant = Color(0xFF31344D),
    onSurfaceVariant = Color(0xFFBDC3DF), outlineVariant = Color(0xFF393C54),
    primary = Color(0xFFB7BDFF), onPrimary = Color(0xFF171857),
    primaryContainer = Color(0xFF38377A), onPrimaryContainer = Color(0xFFE2E3FF),
    secondaryContainer = Color(0xFF303661), onSecondaryContainer = Color(0xFFE2E6FF),
    secondary = Color(0xFFBAC7FF), surfaceTint = Color(0xFF989BFF)
)

@OptIn(ExperimentalTextApi::class)
private val inter = FontFamily(*listOf(400, 500, 600, 700).map { weight ->
    Font(R.font.inter, FontWeight(weight), variationSettings = FontVariation.Settings(
        FontVariation.weight(weight), FontVariation.Setting("opsz", if (weight >= 600) 26f else 16f)))
}.toTypedArray())

private fun face(size: Int, height: Int, weight: Int, spacing: Float) =
    TextStyle(fontFamily = inter, fontSize = size.sp, lineHeight = height.sp,
        fontWeight = FontWeight(weight), letterSpacing = spacing.sp)

private val type = Typography(
    headlineLarge = face(36, 41, 700, -1.2f),
    headlineMedium = face(30, 35, 700, -.9f),
    headlineSmall = face(24, 30, 600, -.6f),
    titleLarge = face(23, 29, 700, -.55f),
    titleMedium = face(18, 23, 600, -.35f),
    titleSmall = face(15, 20, 600, -.2f),
    bodyLarge = face(16, 23, 400, -.2f),
    bodyMedium = face(14, 20, 400, -.12f),
    bodySmall = face(13, 18, 400, 0f),
    labelLarge = face(15, 20, 600, -.15f),
    labelMedium = face(13, 17, 500, 0f),
    labelSmall = face(11, 16, 600, .4f)
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun Modifier.moonlight(): Modifier {
    val night = MaterialTheme.colorScheme.background == dark.background
    return drawWithCache {
        val radius = size.minDimension * 1.06f
        fun glow(color: Long, x: Float, y: Float) = Brush.radialGradient(
            listOf(Color(color), Color.Transparent), Offset(x * size.width, y * size.height), radius)
        val sky = glow(if (night) 0x642E51A4 else 0xA196D8FF, .05f, .29f)
        val lilac = glow(if (night) 0x735A38A9 else 0xB1C5A9FF, 1f, .44f)
        val mist = glow(if (night) 0x453845AB else 0x99B7C9FF, .18f, 1f)
        onDrawBehind {
            drawRect(sky)
            drawRect(lilac)
            drawRect(mist)
        }
    }
}

// Layer the tint and a fine specular edge over the diffuse backdrop. No camera readback.
@Composable
fun Modifier.glass(shape: Shape = MaterialTheme.shapes.large): Modifier {
    val night = MaterialTheme.colorScheme.background == dark.background
    val tint = if (night) Color(0xFF272C48) else Color.White
    val rim = if (night) .28f else .98f
    return dropShadow(shape, Shadow(radius = 15.dp, color = Color(0x18343880), offset = DpOffset(0.dp, 6.dp)))
        .clip(shape)
        .background(Brush.linearGradient(listOf(tint.copy(.86f), tint.copy(.60f), tint.copy(.77f))))
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(rim), Color.White.copy(rim * .19f),
            Color.White.copy(rim * .61f))), shape)
}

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
