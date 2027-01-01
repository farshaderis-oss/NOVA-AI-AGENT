package com.example.novaaiagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import com.example.novaaiagent.domain.model.NovaAppearanceStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LocalNovaAppearanceStyle = compositionLocalOf { NovaAppearanceStyle.LIVING_WATER }

val NovaBlue = Color(0xFF4F7DFF)
val NovaViolet = Color(0xFF7A68F6)
val NovaTeal = Color(0xFF00BFA5)
val NovaAmber = Color(0xFFE5A000)
val NovaRed = Color(0xFFE5484D)
val NovaGreen = Color(0xFF22C55E)
val NovaYellow = Color(0xFFF59E0B)
val NovaPurple = Color(0xFF8B5CF6)

private val NovaDarkColors = darkColorScheme(
    primary = Color(0xFFA8B9FF),
    onPrimary = Color(0xFF17234B),
    primaryContainer = Color(0xFF29365F),
    onPrimaryContainer = Color(0xFFE0E6FF),
    secondary = Color(0xFFD0C3FF),
    onSecondary = Color(0xFF30245A),
    secondaryContainer = Color(0xFF39334F),
    onSecondaryContainer = Color(0xFFE9E2FF),
    tertiary = Color(0xFF9ADCCF),
    onTertiary = Color(0xFF00382F),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE6E7EC),
    surface = Color(0xFF191B21),
    onSurface = Color(0xFFE6E7EC),
    surfaceVariant = Color(0xFF252832),
    onSurfaceVariant = Color(0xFFB7BBC8),
    outline = Color(0xFF414653),
    outlineVariant = Color(0xFF30343E),
    error = Color(0xFFFF8A8A),
    errorContainer = Color(0xFF512326),
    onErrorContainer = Color(0xFFFFDAD8)
)

private val NovaLightColors = lightColorScheme(
    primary = Color(0xFF5146AD),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9E3FF),
    onPrimaryContainer = Color(0xFF14275D),
    secondary = Color(0xFF6856B8),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFECE8FF),
    onSecondaryContainer = Color(0xFF281D58),
    tertiary = Color(0xFF167D70),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF8FC),
    onBackground = Color(0xFF191B22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191B22),
    surfaceVariant = Color(0xFFF0EDF5),
    onSurfaceVariant = Color(0xFF596174),
    outline = Color(0xFFD7DBE6),
    outlineVariant = Color(0xFFE4E7EF),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFE8E6),
    onErrorContainer = Color(0xFF410002)
)

private val NovaShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(30.dp)
)

private val NovaTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 29.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun NovaTheme(
    darkTheme: Boolean,
    appearanceStyle: NovaAppearanceStyle = NovaAppearanceStyle.LIVING_WATER,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalNovaAppearanceStyle provides appearanceStyle) {
        MaterialTheme(
            colorScheme = if (darkTheme) NovaDarkColors else NovaLightColors,
            typography = NovaTypography,
            shapes = NovaShapes,
            content = content
        )
    }
}

object NovaSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

object NovaRadii {
    val chip = 999.dp
    val card = 18.dp
    val sheet = 24.dp
}
