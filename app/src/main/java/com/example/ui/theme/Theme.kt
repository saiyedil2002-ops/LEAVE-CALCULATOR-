package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val BsfLightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = CreamBackground,
    primaryContainer = NavyLight,
    onPrimaryContainer = GoldSoft,
    secondary = GoldAccent,
    onSecondary = NavyDeep,
    secondaryContainer = GoldSoft,
    onSecondaryContainer = NavyPrimary,
    tertiary = GreenRH,
    onTertiary = Color.White,
    tertiaryContainer = GreenRHContainer,
    onTertiaryContainer = GreenRH,
    error = RedGH,
    onError = Color.White,
    errorContainer = RedGHContainer,
    onErrorContainer = RedGH,
    background = CreamBackground,
    onBackground = TextPrimary,
    surface = CreamSurface,
    onSurface = TextPrimary,
    surfaceVariant = CreamVariant,
    onSurfaceVariant = TextSecondary,
    outline = OutlineGold,
    outlineVariant = DividerSubtle
)

val BsfShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BsfLeaveTheme(
    darkStatusIcons: Boolean = true,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = darkStatusIcons
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = true
        }
    }

    MaterialTheme(
        colorScheme = BsfLightColorScheme,
        typography = Typography,
        shapes = BsfShapes,
        content = content
    )
}
