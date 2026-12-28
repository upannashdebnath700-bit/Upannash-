package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF6B8EFF),
    onPrimary = NavyDeep,
    primaryContainer = RoyalBlueDark,
    onPrimaryContainer = Color(0xFFE7EEFF),
    secondary = Color(0xFFA78BFA),
    onSecondary = Color(0xFF1F1147),
    secondaryContainer = VioletDark,
    onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = EmeraldSuccess,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextMuted,
    outline = DarkBorder,
    outlineVariant = Color(0xFF222E4A),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = CoralDarkContainer,
    onErrorContainer = Color(0xFFFECACA)
)

private val LightColorScheme = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = Color.White,
    primaryContainer = RoyalBlueSoft,
    onPrimaryContainer = NavyDeep,
    secondary = IndigoViolet,
    onSecondary = Color.White,
    secondaryContainer = VioletSoft,
    onSecondaryContainer = Color(0xFF2D1A69),
    tertiary = EmeraldSuccess,
    onTertiary = Color.White,
    background = CloudBackground,
    onBackground = InkPrimary,
    surface = SurfaceWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceTint,
    onSurfaceVariant = SlateMuted,
    outline = BorderLight,
    outlineVariant = Color(0xFFECEFF6),
    error = CoralDanger,
    onError = Color.White,
    errorContainer = CoralSoft,
    onErrorContainer = Color(0xFF881326)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun OnlineAgencyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
