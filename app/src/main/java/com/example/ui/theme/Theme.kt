package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ProdLogExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val blueprintSurface: Color,
    val blueprintGridLine: Color,
    val heroStart: Color,
    val heroEnd: Color
)

val LocalProdLogColors = staticCompositionLocalOf {
    ProdLogExtendedColors(
        success = Emerald600,
        onSuccess = Color.White,
        successContainer = Emerald100,
        warning = Amber600,
        onWarning = Color.White,
        warningContainer = Amber100,
        danger = Crimson600,
        onDanger = Color.White,
        dangerContainer = Crimson100,
        blueprintSurface = Slate900,
        blueprintGridLine = Color(0x1FFFFFFF),
        heroStart = Slate900,
        heroEnd = Slate800
    )
}

private val LightColorScheme = lightColorScheme(
    primary = Slate900,
    onPrimary = Slate50,
    primaryContainer = Slate200,
    onPrimaryContainer = Slate900,
    secondary = Amber600,
    onSecondary = Color.White,
    secondaryContainer = Amber100,
    onSecondaryContainer = Amber950,
    tertiary = Emerald600,
    onTertiary = Color.White,
    tertiaryContainer = Emerald100,
    onTertiaryContainer = Emerald950,
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    outline = Slate300,
    outlineVariant = Slate200,
    error = Crimson600,
    onError = Color.White,
    errorContainer = Crimson100,
    onErrorContainer = Crimson700
)

private val DarkColorScheme = darkColorScheme(
    primary = Amber400,
    onPrimary = Slate950,
    primaryContainer = Amber950,
    onPrimaryContainer = Amber100,
    secondary = SteelBlue400,
    onSecondary = Slate950,
    secondaryContainer = SteelBlue950,
    onSecondaryContainer = SteelBlue100,
    tertiary = Emerald500,
    onTertiary = Slate950,
    tertiaryContainer = Emerald950,
    onTertiaryContainer = Emerald100,
    background = Slate950,
    onBackground = Slate50,
    surface = Slate900,
    onSurface = Slate50,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate300,
    outline = Slate600,
    outlineVariant = Slate700,
    error = Crimson400,
    onError = Slate950,
    errorContainer = Crimson950,
    onErrorContainer = Crimson100
)

private val LightExtendedColors = ProdLogExtendedColors(
    success = Emerald600,
    onSuccess = Color.White,
    successContainer = Emerald100,
    warning = Amber600,
    onWarning = Color.White,
    warningContainer = Amber100,
    danger = Crimson600,
    onDanger = Color.White,
    dangerContainer = Crimson100,
    blueprintSurface = Slate900,
    blueprintGridLine = Color(0x18FFFFFF),
    heroStart = Slate900,
    heroEnd = Slate800
)

private val DarkExtendedColors = ProdLogExtendedColors(
    success = Emerald500,
    onSuccess = Slate950,
    successContainer = Emerald950,
    warning = Amber400,
    onWarning = Slate950,
    warningContainer = Amber950,
    danger = Crimson400,
    onDanger = Slate950,
    dangerContainer = Crimson950,
    blueprintSurface = Slate900,
    blueprintGridLine = Color(0x14FFFFFF),
    heroStart = Slate900,
    heroEnd = Slate800
)

val ProdLogShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun ProdLogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalProdLogColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ProdLogTypography,
            shapes = ProdLogShapes,
            content = content
        )
    }
}
