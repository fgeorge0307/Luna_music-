package com.varun.obsidian.core.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Indication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import com.varun.obsidian.core.ui.backdropEffect
import com.varun.obsidian.theme.ObsidianPalette

fun Modifier.obsidianCard(): Modifier = composed {
    this
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
}

/** Pulse only after Compose accepts a click. A drag cancelled by a scrolling parent is silent. */
fun Modifier.tapHapticClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    clickable(enabled = enabled, onClickLabel = onClickLabel, role = role) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

fun Modifier.tapHapticClickable(
    interactionSource: MutableInteractionSource?,
    indication: Indication?,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    clickable(interactionSource, indication, enabled, onClickLabel, role) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

fun Modifier.obsidianClickable(onClick: () -> Unit): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    pressableScale(hapticsEnabled = false)
        .tapHapticClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
}


fun Modifier.shimmer(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translate"
    )
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
    val shimmerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    
    val brush = Brush.linearGradient(
        colors = listOf(color, shimmerColor, color),
        start = Offset(translateAnim - 200f, translateAnim - 200f),
        end = Offset(translateAnim, translateAnim)
    )
    
    this.background(brush)
}

// Theme-aware constants to avoid recreation on every frame
internal val GlassBorderBrush: Brush
    get() = Brush.linearGradient(
        colors = listOf(
            ObsidianPalette.ink.copy(alpha = 0.25f),
            ObsidianPalette.ink.copy(alpha = 0.03f)
        )
    )

internal val GlassFallbackColor: Color
    get() = ObsidianPalette.surface.copy(alpha = 0.90f)
// Haze draws the source content into a layer over backgroundColor before blurring. That
// background must be opaque, otherwise the sharp source underneath bleeds through the
// translucent blur layer and kills the frosted effect.
internal val GlassBackgroundColor: Color
    get() = if (ObsidianPalette.isDark) Color(0xFF0F1117) else ObsidianPalette.surface

private val MinimalBarBorderBrush: Brush
    get() = Brush.linearGradient(
        colors = listOf(
            ObsidianPalette.ink.copy(alpha = 0.12f),
            ObsidianPalette.ink.copy(alpha = 0.02f)
        )
    )
private val MinimalBarFallbackColor: Color
    get() = if (ObsidianPalette.isDark) Color(0xFF08080A).copy(alpha = 0.94f) else ObsidianPalette.ground.copy(alpha = 0.94f)
private val MinimalBarBackgroundColor: Color
    get() = ObsidianPalette.scrim

/**
 * Flicker-free obsidian glass effect.
 * 
 * Uses pre-allocated static HazeStyle and border brush so that the GPU RenderEffect
 * is never torn down and recreated on recomposition frames.
 */
@Composable
internal fun rememberObsidianGlassStyle(blurRadius: Dp = 25.dp): HazeStyle = remember(blurRadius, ObsidianPalette.isDark) {
    HazeStyle(
        blurRadius = blurRadius,
        backgroundColor = GlassBackgroundColor,
        tint = HazeTint(ObsidianPalette.glassVeil),
        noiseFactor = 0.04f
    )
}

@Composable
fun Modifier.obsidianGlassEffect(hazeState: HazeState?, shape: Shape, blurRadius: Dp = 25.dp): Modifier {
    val style = rememberObsidianGlassStyle(blurRadius)
    
    var modifier = this.clip(shape)

    modifier = if (hazeState != null) {
        modifier.backdropEffect(state = hazeState, style = style) {
            inputScale = dev.chrisbanes.haze.HazeInputScale.Fixed(0.25f)
        }
    } else {
        modifier.background(GlassFallbackColor)
    }

    return modifier.border(1.dp, GlassBorderBrush, shape)
}

/**
 * Minimal neutral black-obsidian glass effect with zero colored tint for nav/mini-player bars.
 */
@Composable
fun Modifier.obsidianMinimalGlassEffect(
    hazeState: HazeState?,
    shape: Shape,
    blurRadius: Dp = 25.dp,
    blurEnabledProvider: () -> Boolean = { true },
): Modifier {
    val style = remember(blurRadius, ObsidianPalette.isDark) {
        HazeStyle(
            blurRadius = blurRadius,
            backgroundColor = MinimalBarBackgroundColor,
            tint = HazeTint(ObsidianPalette.glassVeil),
            noiseFactor = 0.02f,
            fallbackTint = HazeTint(MinimalBarFallbackColor),
        )
    }

    var modifier = this.clip(shape)

    modifier = if (hazeState != null) {
        modifier.backdropEffect(state = hazeState, style = style) {
            inputScale = dev.chrisbanes.haze.HazeInputScale.Fixed(0.25f)
            blurEnabled = blurEnabledProvider()
            canDrawArea = { blurEnabledProvider() }
        }
    } else {
        modifier.background(MinimalBarFallbackColor)
    }

    return modifier.border(0.75.dp, MinimalBarBorderBrush, shape)
}

/**
 * Lighter, highly translucent glass effect for small buttons.
 */
@Composable
fun Modifier.lightObsidianGlassEffect(hazeState: HazeState?, shape: Shape, blurRadius: Dp = 20.dp): Modifier {
    val style = remember(blurRadius) {
        HazeStyle(
            blurRadius = blurRadius,
            backgroundColor = Color.White.copy(alpha = 0.15f),
            tint = HazeTint(Color.White.copy(alpha = 0.05f)),
            noiseFactor = 0.05f
        )
    }
    
    var modifier = this.clip(shape)

    modifier = if (hazeState != null) {
        modifier.backdropEffect(state = hazeState, style = style) {
            inputScale = dev.chrisbanes.haze.HazeInputScale.Fixed(0.25f)
        }
    } else {
        modifier.background(Color.White.copy(alpha = 0.15f))
    }

    return modifier.border(1.dp, GlassBorderBrush, shape)
}

fun Modifier.fadingEdge(brush: Brush) = this.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent()
    drawRect(brush = brush, blendMode = BlendMode.DstIn)
}
