package com.example.novaaiagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NovaBlue = Color(0xFF4F7DFF)
val NovaViolet = Color(0xFF7A68F6)
val NovaTeal = Color(0xFF00BFA5)
val NovaAmber = Color(0xFFE5A000)
val NovaRed = Color(0xFFE5484D)
val NovaGreen = Color(0xFF22C55E)
val NovaYellow = Color(0xFFF59E0B)
val NovaPurple = Color(0xFF8B5CF6)

private val NovaDarkColors = darkColorScheme(
    primary = Color(0xFF8FB4FF),
    onPrimary = Color(0xFF0B214A),
    primaryContainer = Color(0xFF203254),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFFC2B7FF),
    onSecondary = Color(0xFF281A63),
    secondaryContainer = Color(0xFF312A52),
    onSecondaryContainer = Color(0xFFEAE5FF),
    tertiary = Color(0xFF5CE1C9),
    background = Color(0xFF13151A),
    onBackground = Color(0xFFEDEFF5),
    surface = Color(0xFF1B1E26),
    onSurface = Color(0xFFEDEFF5),
    surfaceVariant = Color(0xFF242934),
    onSurfaceVariant = Color(0xFFA8B1C2),
    outline = Color(0xFF343B4A),
    error = Color(0xFFFF7A7E),
    errorContainer = Color(0xFF4B1D20),
    onErrorContainer = Color(0xFFFFDAD9)
)

private val NovaLightColors = lightColorScheme(
    primary = Color(0xFF3164E8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3ECFF),
    onPrimaryContainer = Color(0xFF0A245B),
    secondary = Color(0xFF634DD1),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEEEBFF),
    onSecondaryContainer = Color(0xFF1F1254),
    tertiary = Color(0xFF007D6B),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF141821),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141821),
    surfaceVariant = Color(0xFFEEF1F7),
    onSurfaceVariant = Color(0xFF556075),
    outline = Color(0xFFD5DCE8),
    error = Color(0xFFC52824),
    errorContainer = Color(0xFFFDE8E8),
    onErrorContainer = Color(0xFF641210)
)

private val NovaTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 27.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

object NovaSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

object NovaRadii {
    val chip = 999.dp
    val card = 24.dp
    val sheet = 28.dp
    val composer = 28.dp
}

@Composable
fun NovaTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) NovaDarkColors else NovaLightColors,
        typography = NovaTypography,
        content = content
    )
}
