package com.arrullo.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrullo.app.R

/** Paleta de día: crema, melocotón y salvia. */
private val DayScheme = lightColorScheme(
    primary = Color(0xFFE88E74),
    onPrimary = Color(0xFF3B2A25),
    primaryContainer = Color(0xFFFFE2D6),
    onPrimaryContainer = Color(0xFF4A3B36),
    secondary = Color(0xFF6F9E8B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCEDE5),
    onSecondaryContainer = Color(0xFF26443A),
    tertiary = Color(0xFFC98A3A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFBE8CC),
    onTertiaryContainer = Color(0xFF4A3218),
    background = Color(0xFFFFF7EE),
    onBackground = Color(0xFF4A3B36),
    surface = Color(0xFFFFF7EE),
    onSurface = Color(0xFF4A3B36),
    surfaceVariant = Color(0xFFF6E9DD),
    onSurfaceVariant = Color(0xFF7A6A62),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF3E8),
    surfaceContainer = Color(0xFFFBEFE4),
    surfaceContainerHigh = Color(0xFFF7E7DA),
    surfaceContainerHighest = Color(0xFFF2E0D1),
    outline = Color(0xFFD9C6B8),
    outlineVariant = Color(0xFFEADBD0),
    error = Color(0xFFB4533F),
)

/** Paleta de noche: ciruela profunda y ámbar tenue; sin blancos que encandilen. */
private val NightScheme = darkColorScheme(
    primary = Color(0xFFE0A458),
    onPrimary = Color(0xFF2A1E10),
    primaryContainer = Color(0xFF4A3A2A),
    onPrimaryContainer = Color(0xFFF0D9B5),
    secondary = Color(0xFF9DB8A9),
    onSecondary = Color(0xFF1A2A23),
    secondaryContainer = Color(0xFF34403A),
    onSecondaryContainer = Color(0xFFD5E5DC),
    tertiary = Color(0xFFD99484),
    onTertiary = Color(0xFF2E1712),
    tertiaryContainer = Color(0xFF4A2F2A),
    onTertiaryContainer = Color(0xFFF2D3CB),
    background = Color(0xFF1E1A24),
    onBackground = Color(0xFFD9CBB8),
    surface = Color(0xFF1E1A24),
    onSurface = Color(0xFFD9CBB8),
    surfaceVariant = Color(0xFF2A2432),
    onSurfaceVariant = Color(0xFFA8998A),
    surfaceContainerLowest = Color(0xFF17141C),
    surfaceContainerLow = Color(0xFF231E2A),
    surfaceContainer = Color(0xFF2A2432),
    surfaceContainerHigh = Color(0xFF332C3C),
    surfaceContainerHighest = Color(0xFF3A3242),
    outline = Color(0xFF5A5062),
    outlineVariant = Color(0xFF3F3747),
    error = Color(0xFFE08A7A),
)

val Nunito = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

private val base = Typography()

private fun TextStyle.n(weight: FontWeight? = null) = copy(fontFamily = Nunito, fontWeight = weight ?: fontWeight)

private val ArrulloTypography = Typography(
    displayLarge = base.displayLarge.n(FontWeight.ExtraBold),
    displayMedium = base.displayMedium.n(FontWeight.ExtraBold),
    displaySmall = base.displaySmall.n(FontWeight.ExtraBold),
    headlineLarge = base.headlineLarge.n(FontWeight.Bold),
    headlineMedium = base.headlineMedium.n(FontWeight.Bold),
    headlineSmall = base.headlineSmall.n(FontWeight.Bold),
    titleLarge = base.titleLarge.n(FontWeight.Bold),
    titleMedium = base.titleMedium.n(FontWeight.Bold),
    titleSmall = base.titleSmall.n(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.n(),
    bodyMedium = base.bodyMedium.n(),
    bodySmall = base.bodySmall.n(),
    labelLarge = base.labelLarge.n(FontWeight.Bold),
    labelMedium = base.labelMedium.n(FontWeight.SemiBold),
    labelSmall = base.labelSmall.n(FontWeight.SemiBold),
)

/** Números del cronómetro: grandes y de ancho fijo para que no "bailen". */
val ClockStyle = TextStyle(
    fontFamily = Nunito,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 56.sp,
    fontFeatureSettings = "tnum",
)

private val ArrulloShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun ArrulloTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) NightScheme else DayScheme,
        typography = ArrulloTypography,
        shapes = ArrulloShapes,
        content = content,
    )
}
