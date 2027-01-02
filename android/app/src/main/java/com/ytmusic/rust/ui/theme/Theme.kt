package com.ytmusic.rust.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.ytmusic.rust.data.LocalPerformanceProfile
import com.ytmusic.rust.data.PlayerSettings
import com.ytmusic.rust.data.VisualStyle

data class AppColors(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val navBar: Color,
    val accent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color
)

private val DefaultAppColors = AppColors(
    background = Color(0xFF030303),
    surface = Color(0xFF121212),
    surfaceVariant = Color(0xFF212121),
    navBar = Color(0xFF0F0F0F),
    accent = Color(0xFFFF0033),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFAAAAAA),
    divider = Color(0xFF2A2A2A)
)

val LocalAppColors = compositionLocalOf { DefaultAppColors }
val LocalCoverPalette = compositionLocalOf<CoverColorPalette?> { null }
val LocalPlayerSettings = compositionLocalOf { PlayerSettings() }

val YtBlack: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.background

val YtSurface: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.surface

val YtSurfaceVariant: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.surfaceVariant

val YtNavBar: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.navBar

val YtRed: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.accent

val YtTextPrimary: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.textPrimary

val YtTextSecondary: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.textSecondary

val YtDivider: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.divider

private val ExpressiveMaterialYouShapes = Shapes(
    extraSmall = RoundedCornerShape(16.dp),
    small = CircleShape,
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun YtMusicTheme(
    settings: PlayerSettings = PlayerSettings(),
    coverPalette: CoverColorPalette? = null,
    content: @Composable () -> Unit
) {
    val bgTheme = settings.backgroundTheme
    val baseBg = Color(bgTheme.backgroundHex)
    val baseSurface = Color(bgTheme.surfaceHex)
    val baseSurfaceVar = Color(bgTheme.surfaceVariantHex)
    val baseNavBar = Color(bgTheme.navBarHex)
    val baseDivider = Color(bgTheme.dividerHex)
    val baseAccent = Color(settings.accentColor.colorHex)

    val effectivePalette = coverPalette ?: if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
        buildAccentFallbackPalette(settings.accentColor.colorHex)
    } else {
        null
    }

    val useMaterialGlobal = settings.visualStyle == VisualStyle.MATERIAL_YOU &&
        settings.materialYouGlobal &&
        effectivePalette != null
    val useCoverAccent = (useMaterialGlobal && effectivePalette != null) ||
        (coverPalette != null && settings.visualStyle == VisualStyle.LIQUID_GLASS && settings.liquidGlassCoverAccent)

    val targetAccent = when {
        useMaterialGlobal -> effectivePalette!!.primaryAccent
        coverPalette != null && settings.visualStyle == VisualStyle.LIQUID_GLASS && settings.liquidGlassCoverAccent -> coverPalette.primaryAccent
        else -> baseAccent
    }
    val targetBg = if (useMaterialGlobal) lerp(baseBg, effectivePalette!!.surfaceTint, 0.28f) else baseBg
    val targetSurface = if (useMaterialGlobal) lerp(baseSurface, effectivePalette!!.surfaceTint, 0.22f) else baseSurface
    val targetSurfaceVar = if (useMaterialGlobal) lerp(baseSurfaceVar, effectivePalette!!.primaryContainer, 0.24f) else baseSurfaceVar
    val targetNavBar = if (useMaterialGlobal) lerp(baseNavBar, effectivePalette!!.surfaceTint, 0.26f) else baseNavBar
    val targetDivider = if (useMaterialGlobal) lerp(baseDivider, effectivePalette!!.primaryContainer, 0.20f) else baseDivider

    val perf = LocalPerformanceProfile.current
    val animBg: Color
    val animSurface: Color
    val animSurfaceVar: Color
    val animNavBar: Color
    val animAccent: Color
    val animDivider: Color
    if (perf.disableAnimations) {
        animBg = targetBg
        animSurface = targetSurface
        animSurfaceVar = targetSurfaceVar
        animNavBar = targetNavBar
        animAccent = targetAccent
        animDivider = targetDivider
    } else {
        val animSpec = tween<Color>(durationMillis = 420)
        animBg = animateColorAsState(targetBg, animSpec, label = "themeBg").value
        animSurface = animateColorAsState(targetSurface, animSpec, label = "themeSurface").value
        animSurfaceVar = animateColorAsState(targetSurfaceVar, animSpec, label = "themeSurfaceVar").value
        animNavBar = animateColorAsState(targetNavBar, animSpec, label = "themeNavBar").value
        animAccent = animateColorAsState(targetAccent, animSpec, label = "themeAccent").value
        animDivider = animateColorAsState(targetDivider, animSpec, label = "themeDivider").value
    }

    val colors = AppColors(
        background = animBg,
        surface = animSurface,
        surfaceVariant = animSurfaceVar,
        navBar = animNavBar,
        accent = animAccent,
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFAAAAAA),
        divider = animDivider
    )

    val colorScheme = darkColorScheme(
        primary = animAccent,
        onPrimary = Color.White,
        secondary = Color.White,
        onSecondary = animBg,
        background = animBg,
        onBackground = colors.textPrimary,
        surface = animSurface,
        onSurface = colors.textPrimary,
        surfaceVariant = animSurfaceVar,
        onSurfaceVariant = colors.textSecondary,
        outline = animDivider
    )

    CompositionLocalProvider(
        LocalAppColors provides colors,
        LocalCoverPalette provides effectivePalette,
        LocalPlayerSettings provides settings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = if (settings.visualStyle == VisualStyle.MATERIAL_YOU) ExpressiveMaterialYouShapes else MaterialTheme.shapes,
            content = content
        )
    }
}
