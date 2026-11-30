package fr.personal.mesbons.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

/** Indigo accent on neutral surfaces: the app's own identity rather than the wallpaper's colours. */
private val Light = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0E9F8E),
    secondaryContainer = Color(0xFFD5F5EF),
    onSecondaryContainer = Color(0xFF053B35),
    tertiary = Color(0xFF7C3AED),
    background = Color(0xFFF5F6FA),
    surface = Color(0xFFF5F6FA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFD),
    surfaceContainer = Color(0xFFF0F1F6),
    surfaceContainerHigh = Color(0xFFEBECF2),
    surfaceContainerHighest = Color(0xFFE4E6EE),
    onSurface = Color(0xFF15171C),
    onSurfaceVariant = Color(0xFF5D6170),
    outlineVariant = Color(0xFFDDE0E8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA5B4FC),
    onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF3730A3),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF5EEAD4),
    secondaryContainer = Color(0xFF134E48),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFFC4B5FD),
    background = Color(0xFF0F1115),
    surface = Color(0xFF0F1115),
    surfaceContainerLowest = Color(0xFF181B21),
    surfaceContainerLow = Color(0xFF1B1E25),
    surfaceContainer = Color(0xFF20232B),
    surfaceContainerHigh = Color(0xFF262A33),
    surfaceContainerHighest = Color(0xFF2E323C),
    onSurface = Color(0xFFE8EAF0),
    onSurfaceVariant = Color(0xFFA3A8B8),
    outlineVariant = Color(0xFF353A45),
)

private val AppTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun MesBonsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        content = content,
    )
}
