package com.sour.duoremote.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sour.duoremote.ui.theme.LocalDuoColors

/**
 * Shared focus ring for every gamepad/touch surface.
 *
 * Outer ring: 2dp gap then 2dp ring following the control's own corner radius. When the
 * focus-ring style enables glow, a soft halo is drawn outside the ring. Dense list rows can
 * request the inset variant so the ring is not clipped by scrolling containers.
 */
@Composable
fun Modifier.duoFocusRing(
    focused: Boolean,
    radius: Dp,
    color: Color = LocalDuoColors.current.focusRing,
    outer: Boolean = true,
): Modifier {
    val colors = LocalDuoColors.current
    val glow = colors.focusRingGlow
    return drawWithContent {
        drawContent()
        if (!focused) return@drawWithContent
        val gap = 2.dp.toPx()
        val ring = 2.dp.toPx()
        if (outer) {
            // Stroke is centred on the path, so offset by gap + ring/2 to leave a 2dp gap.
            val pathOffset = gap + ring / 2f
            if (glow) {
                val glowExtra = 1.5.dp.toPx()
                val glowOffset = pathOffset + glowExtra
                drawRoundRect(
                    color = color.copy(alpha = 0.26f),
                    topLeft = Offset(-glowOffset, -glowOffset),
                    size = Size(size.width + glowOffset * 2, size.height + glowOffset * 2),
                    cornerRadius = CornerRadius(radius.toPx() + glowOffset),
                    style = Stroke(ring),
                )
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(-pathOffset, -pathOffset),
                size = Size(size.width + pathOffset * 2, size.height + pathOffset * 2),
                cornerRadius = CornerRadius(radius.toPx() + pathOffset),
                style = Stroke(ring),
            )
        } else {
            val inset = gap
            val innerW = (size.width - inset * 2).coerceAtLeast(0f)
            val innerH = (size.height - inset * 2).coerceAtLeast(0f)
            val innerRadius = CornerRadius((radius.toPx() - inset).coerceAtLeast(0f))
            if (glow) {
                drawRoundRect(
                    color = color.copy(alpha = 0.22f),
                    topLeft = Offset(inset, inset),
                    size = Size(innerW, innerH),
                    cornerRadius = innerRadius,
                    style = Stroke(ring * 2f),
                )
            }
            drawRoundRect(
                color = colors.bg,
                topLeft = Offset(inset, inset),
                size = Size(innerW, innerH),
                cornerRadius = innerRadius,
                style = Stroke(ring * 2.4f),
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(inset, inset),
                size = Size(innerW, innerH),
                cornerRadius = innerRadius,
                style = Stroke(ring),
            )
        }
    }
}

/** Shared pressable surface: 90ms press scale plus the unified focus ring. */
@Composable
fun DuoPressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 12.dp,
    focused: Boolean = false,
    enabled: Boolean = true,
    pressScale: Float = 0.975f,
    content: @Composable BoxScope.(pressed: Boolean) -> Unit,
) {
    val feedback = feedbackAction(onClick)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressScale else 1f,
        animationSpec = tween(90),
        label = "duo-press-scale",
    )
    Box(
        modifier = modifier
            .duoFocusRing(focused && enabled, radius)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = { feedback() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        content(pressed && enabled)
    }
}
