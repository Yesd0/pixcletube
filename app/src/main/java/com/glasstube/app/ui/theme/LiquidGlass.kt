package com.glasstube.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.RefractionProfile
import dev.chrisbanes.haze.glass.hazeGlass

@Immutable
data class GlassConfig(
    val frostedBlurDp: Float = 18f,
    val opacity: Float = 0.34f,
    val refractionLevel: Float = 0.78f,
    val isMinimal: Boolean = false
)

val LocalGlassConfig = compositionLocalOf { GlassConfig() }

/**
 * Clean OLED Obsidian canvas.
 */
@Composable
fun AmbientMonochromeBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MonochromeColors.Obsidian)
    )
}

/**
 * Apple Liquid Glass surface — reserved EXCLUSIVELY for the floating bottom dock
 * (and the Live Dock Glass Preview inside Settings).
 *
 * Root cause fix for the old rectangle seam:
 *  - We now pass `shape(shape)` directly into `GlassStyle` so Haze 2.2's masking,
 *    curved lens refraction, and lighting follow the exact rounded corners.
 *  - We use `RefractionProfile.Surface` (smooth curved Apple-style lens bending across
 *    the surface) instead of `RefractionProfile.Edge` (which drew an inner box seam).
 *  - We explicitly zero out Haze's internal `edgeOutline` and draw a single crisp
 *    specular hairline along the exact shape perimeter via `drawOutline`.
 */
@Composable
fun Modifier.liquidGlassOverlay(
    hazeState: HazeState,
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = 0.75.dp,
    edgeRefractionWidth: Dp = 14.dp,
    refractionMultiplier: Float? = null,
    overrideBlurDp: Float? = null,
    overrideOpacity: Float? = null
): Modifier {
    val cfg = LocalGlassConfig.current
    val effRefraction = (refractionMultiplier ?: cfg.refractionLevel).coerceIn(0f, 1.4f)
    val effBlur = (overrideBlurDp ?: cfg.frostedBlurDp).coerceIn(0f, 28f)
    val effOpacity = (overrideOpacity ?: cfg.opacity).coerceIn(0.06f, 0.94f)

    val usePureSolid = cfg.isMinimal || (effBlur < 0.8f && effRefraction < 0.06f)

    val topAlpha = (0.20f + 0.24f * effRefraction).coerceIn(0.16f, 0.56f)
    val midAlpha = (0.06f + 0.07f * effRefraction).coerceIn(0.04f, 0.18f)
    val botAlpha = (0.14f + 0.18f * effRefraction).coerceIn(0.10f, 0.40f)
    val rimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = topAlpha),
            Color.White.copy(alpha = midAlpha),
            Color.White.copy(alpha = botAlpha)
        )
    )

    if (usePureSolid) {
        val solidTint = Color(0xFF141418).copy(alpha = effOpacity.coerceAtLeast(0.88f))
        return this
            .clip(shape)
            .background(solidTint)
            .drawWithContent {
                drawContent()
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(outline = outline, brush = rimBrush, style = Stroke(width = borderWidth.toPx()))
            }
    }

    val safeStrength = (0.24f + effRefraction * 0.52f).coerceIn(0.0f, 0.96f)
    val safeDisplacement = (4.dp + 12.dp * effRefraction).coerceIn(0.dp, 22.dp)
    val safeHeightFraction = (0.18f + effRefraction * 0.16f).coerceIn(0.10f, 0.42f)
    val darkTint = Color(0xFF0E0E14).copy(alpha = effOpacity)

    val style = remember(shape, darkTint, effBlur, safeStrength, safeDisplacement, safeHeightFraction) {
        GlassStyle.clear.then {
            if (shape is RoundedCornerShape) {
                shape(shape)
            }
            tint(darkTint)
            edgeOutline(color = Color.Transparent, width = 0.dp)
            optics(
                GlassOptics.clear.copy(
                    blurRadius = OpticalSizeValue.Fixed(effBlur.dp),
                    refractionProfile = RefractionProfile.Surface,
                    refractionStrength = safeStrength,
                    refractionHeightFraction = safeHeightFraction,
                    refractionDisplacement = safeDisplacement
                )
            )
        }
    }

    return this
        .clip(shape)
        .hazeGlass(
            input = HazeInput.Sources(hazeState),
            style = style
        )
        .drawWithContent {
            drawContent()
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(outline = outline, brush = rimBrush, style = Stroke(width = borderWidth.toPx()))
        }
}

/**
 * Clean matte rounded-corner container for header controls (Search + Settings, Accounts).
 * Deliberately does NOT use glass/blur so Liquid Glass stays exclusively on the dock.
 */
@Composable
fun GlassActionBox(
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MonochromeColors.Graphite)
            .border(0.8.dp, MonochromeColors.BorderHairline, shape),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Clean matte circular action button (glass is reserved exclusively for the dock).
 */
@Composable
fun ClearGlassCircleButton(
    hazeState: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    refractionMultiplier: Float? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MonochromeColors.Graphite)
            .border(0.8.dp, MonochromeColors.BorderHairline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Clean, high-contrast elevated container for settings groups, dialogs, and empty states.
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val bgBrush = Brush.verticalGradient(
        listOf(MonochromeColors.Graphite, Color(0xFF1C1C20))
    )
    val base = modifier
        .clip(shape)
        .background(bgBrush)
        .border(0.75.dp, MonochromeColors.BorderHairline, shape)
    val finalMod = if (onClick != null) base.clickable(onClick = onClick) else base
    Box(modifier = finalMod, content = content)
}

/**
 * Crisp tonal pill chip: matte charcoal when selected, transparent when idle.
 */
@Composable
fun MonochromeGlassPill(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    val fill = if (selected) MonochromeColors.Smoke else Color.Transparent
    val textColor = if (selected) MonochromeColors.PureLight else MonochromeColors.Silver
    val borderColor = if (selected) MonochromeColors.BorderHairline else Color.Transparent

    Row(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .border(if (selected) 0.8.dp else 0.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.labelMedium.copy(
                color = textColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}
