package com.mippci.transmisiones.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Definición del tema visual Material 3 de la aplicación MIPPCI.
 * Por defecto aplica el esquema oscuro de alto contraste para uso operativo en exteriores y sala Master.
 */

// Esquema de colores oscuro principal
private val MippciDarkColorScheme = darkColorScheme(
    primary = MippciAmber,
    onPrimary = Color.Black,
    primaryContainer = MippciBlue,
    onPrimaryContainer = Color.White,
    secondary = MippciLightBlue,
    onSecondary = Color.White,
    secondaryContainer = SlateSurfaceVariant,
    onSecondaryContainer = TextLight,
    tertiary = MippciRed,
    onTertiary = Color.White,
    background = SlateBackground,
    onBackground = TextLight,
    surface = SlateSurface,
    onSurface = TextLight,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = TextLight,
    error = StatusRed,
    onError = Color.White
)

// Esquema claro alternativo de respaldo
private val MippciLightColorScheme = lightColorScheme(
    primary = MippciBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = MippciBlue,
    secondary = MippciLightBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFF6FF),
    onSecondaryContainer = MippciBlue,
    tertiary = MippciRed,
    onTertiary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF334155),
    error = MippciRed,
    onError = Color.White
)

/** Contenedor raíz que aplica colores y tipografía a toda la jerarquía de Compose. */
@Composable
fun MippciTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MippciDarkColorScheme else MippciLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
