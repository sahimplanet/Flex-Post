package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.AppearanceMode

@Immutable
data class FlexExtendedColors(
    val hairline: Color,
    val threadLine: Color,
    val likeRose: Color,
    val repostEmerald: Color,
    val verifiedCobalt: Color,
    val warningAmber: Color,
    val dangerCrimson: Color,
    val mutedText: Color,
    val elevatedCard: Color,
    val isDark: Boolean
)

val LocalFlexColors = staticCompositionLocalOf {
    FlexExtendedColors(
        hairline = LightHairline,
        threadLine = LightThreadLine,
        likeRose = LikeRose,
        repostEmerald = RepostEmerald,
        verifiedCobalt = CobaltPrimary,
        warningAmber = WarningAmber,
        dangerCrimson = DangerCrimson,
        mutedText = SlateMuted,
        elevatedCard = PureWhiteSurface,
        isDark = false
    )
}

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = CobaltPrimary,
    secondary = ObsidianInk,
    onSecondary = Color.White,
    secondaryContainer = SoftSlateContainer,
    onSecondaryContainer = ObsidianInk,
    background = AlabasterBg,
    onBackground = ObsidianInk,
    surface = PureWhiteSurface,
    onSurface = ObsidianInk,
    surfaceVariant = SoftSlateContainer,
    onSurfaceVariant = SlateMuted,
    outline = LightHairline,
    outlineVariant = LightThreadLine,
    error = DangerCrimson,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltBright,
    onPrimary = ObsidianBg,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = CobaltBright,
    secondary = SnowInk,
    onSecondary = ObsidianBg,
    secondaryContainer = ElevatedCarbon,
    onSecondaryContainer = SnowInk,
    background = ObsidianBg,
    onBackground = SnowInk,
    surface = CarbonSurface,
    onSurface = SnowInk,
    surfaceVariant = ElevatedCarbon,
    onSurfaceVariant = SteelMuted,
    outline = DarkHairline,
    outlineVariant = DarkThreadLine,
    error = DangerCrimson,
    onError = Color.White
)

val FlexShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FlexTheme(
    appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        FlexExtendedColors(
            hairline = DarkHairline,
            threadLine = DarkThreadLine,
            likeRose = LikeRose,
            repostEmerald = RepostEmerald,
            verifiedCobalt = CobaltBright,
            warningAmber = WarningAmber,
            dangerCrimson = DangerCrimson,
            mutedText = SteelMuted,
            elevatedCard = CarbonSurface,
            isDark = true
        )
    } else {
        FlexExtendedColors(
            hairline = LightHairline,
            threadLine = LightThreadLine,
            likeRose = LikeRose,
            repostEmerald = RepostEmerald,
            verifiedCobalt = CobaltPrimary,
            warningAmber = WarningAmber,
            dangerCrimson = DangerCrimson,
            mutedText = SlateMuted,
            elevatedCard = PureWhiteSurface,
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalFlexColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FlexTypography,
            shapes = FlexShapes,
            content = content
        )
    }
}

object FlexThemeTokens {
    val colors: FlexExtendedColors
        @Composable get() = LocalFlexColors.current
}
