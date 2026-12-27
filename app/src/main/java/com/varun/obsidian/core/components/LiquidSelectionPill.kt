package com.varun.obsidian.core.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.varun.obsidian.theme.ObsidianPalette

/**
 * Liquid Selection Pill for the bottom navigation bar.
 *
 * Implements a fluid, physics-driven translucent selection pill:
 * - Resting State: Sleek, dark glass highlight pill with subtle primary accent gradient.
 * - Lifted / Dragging State: Inflated liquid droplet that expands past resting bounds,
 *   stretches and squashes dynamically with movement acceleration, and displays an illuminated
 *   specular rim and contact shadow.
 */
@Composable
fun LiquidSelectionPill(
    motion: LiquidPillMotion,
    itemCount: Int,
    modifier: Modifier = Modifier
) {
    val validItemCount = itemCount.coerceAtLeast(1)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(1f / validItemCount)
            // Read motion values inside the layer/draw lambdas so motion frames skip recomposition.
            .graphicsLayer {
                val presence = motion.liquidPresence

                // Translation across tabs in tab coordinates
                translationX = size.width * motion.position

                // Liquid deformation:
                // liftX and liftY expand the pill outward on touch/travel
                // deviation applies acceleration-driven squash/stretch along movement direction
                val liftScaleX = 1f + 0.08f * motion.liftX
                val liftScaleY = 1f + 0.08f * motion.liftY

                scaleX = liftScaleX * (1f + motion.deviation)
                scaleY = liftScaleY * (1f - motion.deviation)

                shape = CircleShape
                clip = true
                shadowElevation = if (presence > 0.01f) 8.dp.toPx() * presence else 0f
                ambientShadowColor = Color.Black.copy(alpha = 0.35f * presence)
                spotShadowColor = Color.Black.copy(alpha = 0.40f * presence)
            }
            .drawBehind {
                val presence = motion.liquidPresence
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            // Opposite of ink: darkens dark glass under white icons, brightens light glass under dark icons.
                            ObsidianPalette.ground.copy(alpha = 0.20f + 0.08f * presence),
                            ObsidianPalette.ground.copy(alpha = 0.12f + 0.05f * presence)
                        )
                    )
                )
                if (presence > 0.02f) {
                    val strokePx = 0.75.dp.toPx()
                    val inset = strokePx * 0.5f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ObsidianPalette.ink.copy(alpha = 0.24f * presence),
                                ObsidianPalette.ink.copy(alpha = 0.06f * presence),
                                Color.Transparent
                            )
                        ),
                        topLeft = Offset(inset, inset),
                        size = Size(
                            (size.width - strokePx).coerceAtLeast(0f),
                            (size.height - strokePx).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius((size.minDimension - strokePx).coerceAtLeast(0f) * 0.5f),
                        style = Stroke(width = strokePx)
                    )
                }
            }
    )
}
