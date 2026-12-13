package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val PandaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun PandaCloneTheme(
    mode: PandaThemeMode = PandaThemeMode.LOGO,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (mode) {
        PandaThemeMode.CLARO -> lightColorScheme(
            primary = SlateNavyTopBar,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDBEAFE),
            onPrimaryContainer = SlateNavyDark,
            secondary = PandaBlueAccent,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE0F2FE),
            onSecondaryContainer = Color(0xFF0C4A6E),
            tertiary = PandaAmberAccent,
            onTertiary = Color.White,
            error = PandaCoralAccent,
            onError = Color.White,
            background = PureWhiteBg,
            onBackground = InkPrimary,
            surface = PureWhiteBg,
            onSurface = InkPrimary,
            surfaceVariant = SoftGridSurface,
            onSurfaceVariant = InkSecondary,
            surfaceContainerLow = PureWhiteBg,
            surfaceContainer = SoftGridSurface,
            surfaceContainerHigh = Color(0xFFF1F5F9),
            outline = DividerSlate,
            outlineVariant = HairlineGridBorder,
        )
        PandaThemeMode.OSCURO -> darkColorScheme(
            primary = PandaBlueAccent,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF1E3A5F),
            onPrimaryContainer = Color(0xFFDBEAFE),
            secondary = PandaCyanAccent,
            onSecondary = Color.Black,
            tertiary = PandaAmberAccent,
            error = PandaCoralAccent,
            background = PureWhiteBg,
            onBackground = InkPrimary,
            surface = PureWhiteBg,
            onSurface = InkPrimary,
            surfaceVariant = SoftGridSurface,
            onSurfaceVariant = InkSecondary,
            surfaceContainerLow = PureWhiteBg,
            surfaceContainer = SoftGridSurface,
            surfaceContainerHigh = Color(0xFF273449),
            outline = DividerSlate,
            outlineVariant = HairlineGridBorder,
        )
        PandaThemeMode.LOGO -> darkColorScheme(
            primary = Color(0xFFB400FF),
            onPrimary = Color.White,
            primaryContainer = Color(0xFF3B2178),
            onPrimaryContainer = Color(0xFFF0E6FF),
            secondary = Color(0xFF00CFFF),
            onSecondary = Color.Black,
            secondaryContainer = Color(0xFF0B2B4A),
            onSecondaryContainer = Color(0xFFD6F4FF),
            tertiary = Color(0xFF00CFFF),
            error = PandaCoralAccent,
            background = PureWhiteBg,
            onBackground = InkPrimary,
            surface = PureWhiteBg,
            onSurface = InkPrimary,
            surfaceVariant = SoftGridSurface,
            onSurfaceVariant = InkSecondary,
            surfaceContainerLow = PureWhiteBg,
            surfaceContainer = SoftGridSurface,
            surfaceContainerHigh = Color(0xFF2E1A5E),
            outline = DividerSlate,
            outlineVariant = HairlineGridBorder,
        )
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PandaTypography,
        shapes = PandaShapes,
        content = content,
    )
}
