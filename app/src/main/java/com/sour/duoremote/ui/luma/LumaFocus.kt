// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.luma

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sour.duoremote.ui.components.duoFocusRing
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.input.GamepadStyle
import com.sour.duoremote.ui.theme.LocalDuoColors

/**
 * Local gamepad labels and focus ring, transplanted from LumaDuo.
 *
 * Canonical keys stay Xbox-style: A activates, B backs out. The window entry point has
 * already normalised Retro-style swaps, so handlers never normalise twice.
 */
object DuoKeys {
    data class Labels(
        val confirm: String,
        val back: String,
        val action: String,
        val secondary: String,
    )

    val Confirm = Key.ButtonA
    val Back = Key.ButtonB
    const val ConfirmLabel = "B"
    const val BackLabel = "A"

    fun labels(style: GamepadStyle): Labels = Labels(
        confirm = style.confirmLabel,
        back = style.backLabel,
        action = style.actionLabel,
        secondary = style.secondaryLabel,
    )
}

/** Physical button labels for the selected ABXY layout. */
val LocalDuoKeys = staticCompositionLocalOf { DuoKeys.labels(GamepadStyle.XBOX) }

/** Remembers the last focused shell control so overlays can restore it. */
class DuoFocusMemory {
    var last: FocusRequester? = null

    /** Number of controls currently holding Compose focus; 0 means the tree is unfocused. */
    var focusCount by mutableIntStateOf(0)
}

val LocalDuoFocusMemory = staticCompositionLocalOf<DuoFocusMemory?> { null }

/**
 * High-contrast white ring with a dark separator. Gold/cyan mean selection; the ring
 * means "the controller is here".
 */
@Composable
fun Modifier.lumaFocusRing(
    cornerRadius: Dp,
    focused: Boolean,
    outer: Boolean = false,
): Modifier = duoFocusRing(focused = focused, radius = cornerRadius, outer = outer)

/** Single focus/click surface for touch and controller. */
@Composable
fun LumaFocusable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    onNavigateKey: ((Key) -> Boolean)? = null,
    onFocused: ((Boolean) -> Unit)? = null,
    outerRing: Boolean = false,
    extraFocusProperties: FocusProperties.() -> Unit = {},
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = tween(90),
        label = "luma-press-scale",
    )
    val selfFocus = focusRequester ?: remember { FocusRequester() }
    val memory = LocalDuoFocusMemory.current

    // Do not reclaim focus after activation: onClick may be a rail item that intentionally
    // moves focus into the content (`focusManager.moveFocus`). Re-requesting here would pull
    // the ring back to the rail and make B look dead on a freshly opened app.
    val feedback = feedbackAction(onClick)
    fun activate() {
        feedback()
    }
    Box(
        modifier = modifier
            .focusRequester(selfFocus)
            .focusProperties(extraFocusProperties)
            .onFocusChanged {
                val wasFocused = focused
                focused = it.isFocused
                if (it.isFocused) {
                    memory?.last = selfFocus
                    if (!wasFocused && memory != null) memory.focusCount += 1
                } else if (wasFocused && memory != null) {
                    memory.focusCount = (memory.focusCount - 1).coerceAtLeast(0)
                }
                onFocused?.invoke(it.isFocused)
            }
            // BiliDuo keeps an explicit focus target before clickable. Clickable alone does
            // not accept programmatic focus after a launcher tap (touch mode), which leaves
            // the shell without a ring until a key is pressed.
            .onKeyEvent { event ->
                if (enabled && event.type == KeyEventType.KeyDown) {
                    when {
                        event.key == DuoKeys.Confirm ||
                            event.key == Key.DirectionCenter ||
                            event.key == Key.Enter ||
                            event.key == Key.NumPadEnter -> {
                            activate()
                            true
                        }
                        onNavigateKey?.invoke(event.key) == true -> true
                        else -> false
                    }
                } else {
                    false
                }
            }
            .focusable(enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = { activate() },
            )
            .lumaFocusRing(cornerRadius, focused && enabled, outer = outerRing)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
    ) {
        content(focused && enabled)
    }
}
