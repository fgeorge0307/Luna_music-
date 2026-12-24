package com.varun.obsidian.core.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.varun.obsidian.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

internal enum class SkipArrow { EXIT, TRAVEL, ENTER }

internal data class SkipArrowFrame(
    val translationX: Float,
    val scale: Float,
    val alpha: Float,
)

/**
 * Pure kinematics for one of the three arrows in the skip conveyor: exiting, traveling, entering.
 * [progress] is the 0..1 click animation, [slotSpacingPx] the distance between arrow slots,
 * [bouncePx] the overshoot of the docking triangle, [dockShiftPx] the entering triangle's nudge.
 */
internal fun computeSkipArrowFrame(
    progress: Float,
    slotSpacingPx: Float,
    bouncePx: Float,
    dockShiftPx: Float,
    isNext: Boolean,
    arrow: SkipArrow,
): SkipArrowFrame {
    val p = progress.coerceIn(0f, 1f)
    val dockP = ((p - 0.65f) / 0.35f).coerceIn(0f, 1f)
    val sinDock = sin(dockP * PI.toFloat())
    val docked = p > 0.65f

    return when (arrow) {
        SkipArrow.EXIT -> {
            val tExit = (p / 0.45f).coerceIn(0f, 1f)
            SkipArrowFrame(
                translationX = if (isNext) {
                    slotSpacingPx + slotSpacingPx * 0.50f * tExit
                } else {
                    -slotSpacingPx * 0.50f * tExit
                },
                scale = (1f - tExit).coerceAtLeast(0.001f),
                alpha = (1f - tExit).coerceIn(0f, 1f),
            )
        }
        SkipArrow.TRAVEL -> {
            val overshoot = if (docked) sinDock * bouncePx else 0f
            SkipArrowFrame(
                translationX = if (isNext) {
                    slotSpacingPx * p + overshoot
                } else {
                    slotSpacingPx * (1f - p) - overshoot
                },
                scale = if (docked) {
                    1f + 0.06f * sinDock
                } else {
                    (1f - 0.06f * sin((p / 0.65f) * PI.toFloat())).coerceIn(0.94f, 1f)
                },
                alpha = 1f,
            )
        }
        SkipArrow.ENTER -> {
            val tEnter = ((p - 0.10f) / 0.90f).coerceIn(0f, 1f)
            val scaleIn = tEnter.coerceAtLeast(0.001f)
            val dockInShift = if (docked) sinDock * dockShiftPx else 0f
            SkipArrowFrame(
                translationX = if (isNext) {
                    -slotSpacingPx * 0.20f * (1f - tEnter) - dockInShift
                } else {
                    slotSpacingPx + slotSpacingPx * 0.20f * (1f - tEnter) + dockInShift
                },
                scale = if (docked) {
                    (scaleIn + 0.04f * sinDock).coerceIn(0.001f, 1.05f)
                } else {
                    scaleIn
                },
                alpha = tEnter,
            )
        }
    }
}

/**
 * Fluid per-triangle Skip (Next / Previous) button with
 * continuous conveyor motion and magnetic docking attachment bounce.
 *
 * For Next:
 * - Lead right triangle glides forward and shrinks from normal (1.0) down to 0 while fading out.
 * - Center traveling triangle glides smoothly from slot 0 to slot 1, overshooting slightly
 *   and bouncing into place as it attaches alongside the entering triangle.
 * - Entering triangle emerges at slot 0 from miniature (0.0) expanding to full size (1.0)
 *   and locking in sync with the docking bounce.
 *
 * For Previous:
 * - Lead left triangle glides backward and shrinks from normal (1.0) down to 0 while fading out.
 * - Center traveling triangle glides smoothly from slot 1 to slot 0, overshooting slightly
 *   and bouncing into place as it attaches alongside the entering triangle.
 * - Entering triangle emerges at slot 1 from miniature (0.0) expanding to full size (1.0)
 *   and locking in sync with the docking bounce.
 */
@Composable
fun ObsidianSkipButton(
    isNext: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 38.dp,
    tint: Color = Color.White,
    enabled: Boolean = true
) {
    val coroutineScope = rememberCoroutineScope()
    val anim = remember { Animatable(0f) }
    var animJob by remember { mutableStateOf<Job?>(null) }

    // Double-arrow aspect ratio: width=39, height=34.
    // Each single arrow viewport width=19.5149.
    val triangleWidth = iconSize * (19.5149f / 39f)
    val triangleHeight = iconSize * (34f / 39f)
    val slotSpacing = iconSize - triangleWidth

    Box(
        modifier = modifier
            .then(if (enabled) Modifier.pressableScale() else Modifier)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = {
                    onClick()
                    animJob?.cancel()
                    animJob = coroutineScope.launch {
                        anim.snapTo(0f)
                        anim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 470,
                                easing = CubicBezierEasing(0.20f, 0.0f, 0.20f, 1.0f)
                            )
                        )
                        anim.snapTo(0f)
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        // Inner Box has width = iconSize. Zero clipToBounds so arrows scale cleanly without cutout edge.
        Box(
            modifier = Modifier.size(width = iconSize, height = triangleHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            val outIcon = if (isNext) R.drawable.ic_player_single_arrow else R.drawable.ic_player_single_arrow_left
            val enterDescription = if (isNext) "Next" else "Previous"

            // Read anim.value only inside graphicsLayer lambdas so conveyor frames skip recomposition.
            for (arrow in SkipArrow.entries) {
                Box(
                    modifier = Modifier
                        .size(width = triangleWidth, height = triangleHeight)
                        .graphicsLayer {
                            val frame = computeSkipArrowFrame(
                                progress = anim.value,
                                slotSpacingPx = slotSpacing.toPx(),
                                bouncePx = 2.2f.dp.toPx(),
                                dockShiftPx = 0.8f.dp.toPx(),
                                isNext = isNext,
                                arrow = arrow,
                            )
                            translationX = frame.translationX
                            scaleX = frame.scale
                            scaleY = frame.scale
                            alpha = frame.alpha
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(outIcon),
                        contentDescription = if (arrow == SkipArrow.ENTER) enterDescription else null,
                        tint = tint,
                        modifier = Modifier.size(width = triangleWidth, height = triangleHeight)
                    )
                }
            }
        }
    }
}
