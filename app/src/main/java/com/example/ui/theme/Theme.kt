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
data class WealthSemanticColors(
    val profit: Color,
    val loss: Color,
    val warning: Color,
    val gold: Color,
    val goldSoft: Color,
    val heroDark: Color,
    val heroDarkSecondary: Color
)

val LocalWealthColors = staticCompositionLocalOf {
    WealthSemanticColors(
        profit = ProfitGreenLight,
        loss = LossCrimsonLight,
        warning = WarningAmberLight,
        gold = GoldBrushed,
        goldSoft = GoldSoft,
        heroDark = EmeraldDeep,
        heroDarkSecondary = EmeraldPrimary
    )
}

private val LightWealthColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldSurfaceTint,
    onPrimaryContainer = EmeraldDeep,
    secondary = GoldDark,
    onSecondary = Color.White,
    secondaryContainer = GoldSoft,
    onSecondaryContainer = EmeraldDeep,
    tertiary = EmeraldBright,
    onTertiary = Color.White,
    background = IvoryBackground,
    onBackground = InkPrimary,
    surface = IvorySurface,
    onSurface = InkPrimary,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = IvoryOutline,
    outlineVariant = Color(0xFFE7E3D8),
    error = LossCrimsonLight,
    onError = Color.White
)

private val DarkWealthColorScheme = darkColorScheme(
    primary = EmeraldMint,
    onPrimary = EmeraldDeep,
    primaryContainer = EmeraldPrimary,
    onPrimaryContainer = EmeraldMint,
    secondary = GoldHighlight,
    onSecondary = EmeraldDeep,
    secondaryContainer = Color(0xFF3E3111),
    onSecondaryContainer = GoldHighlight,
    tertiary = EmeraldBright,
    onTertiary = Color.White,
    background = ObsidianBackground,
    onBackground = IvoryInk,
    surface = ObsidianSurface,
    onSurface = IvoryInk,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = IvoryInkMuted,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1F3830),
    error = LossCrimsonDark,
    onError = Color(0xFF3B0909)
)

private val WealthShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MoneyManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkWealthColorScheme else LightWealthColorScheme
    val semanticColors = if (darkTheme) {
        WealthSemanticColors(
            profit = ProfitGreenDark,
            loss = LossCrimsonDark,
            warning = WarningAmberDark,
            gold = GoldHighlight,
            goldSoft = Color(0xFF34290E),
            heroDark = Color(0xFF0A261F),
            heroDarkSecondary = Color(0xFF123F32)
        )
    } else {
        WealthSemanticColors(
            profit = ProfitGreenLight,
            loss = LossCrimsonLight,
            warning = WarningAmberLight,
            gold = GoldBrushed,
            goldSoft = GoldSoft,
            heroDark = EmeraldDeep,
            heroDarkSecondary = EmeraldPrimary
        )
    }

    CompositionLocalProvider(LocalWealthColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = WealthShapes,
            content = content
        )
    }
}
