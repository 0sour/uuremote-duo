// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.luma

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Local gamepad labels and focus ring, transplanted from LumaDuo.
 *
 * Canonical keys stay Xbox-style: A activates, B backs out. The window entry point has
 * already normalised Retro-style swaps, so handlers never normalise twice.
 */
object DuoKeys {
    data class Labels(val confirm: String, val back: String)

    val Confirm = Key.ButtonA
    val Back = Key.ButtonB
    const val ConfirmLabel = "B"
    const val BackLabel = "A"

    fun labels(context: Context): Labels {
        return try {
            val resolver = context.contentResolver
            val flip = Settings.System.getInt(resolver, "flip_button_layout", 1)
            val temp = Settings.System.getInt(resolver, "temp_abxy_layout_mode", 0)
            val noGamepad = Settings.System.getInt(
                resolver,
                "no_create_gamepad_button_layout",
                0,
            )
            when {
                noGamepad != 0 -> Labels(ConfirmLabel, BackLabel)
                flip == 0 || temp == 1 -> Labels("A", "B")
                else -> Labels(ConfirmLabel, BackLabel)
            }
        } catch (e: RuntimeException) {
            Labels(ConfirmLabel, BackLabel)
        }
    }
}

/** Remembers the last focused shell control so overlays can restore it. */
class DuoFocusMemory {
    var last: FocusRequester? = null
}

val LocalDuoFocusMemory = staticCompositionLocalOf<DuoFocusMemory?> { null }

/**
 * High-contrast white ring with a dark separator. Gold/cyan mean selection; the ring
 * means "the controller is here".
 */
fun Modifier.lumaFocusRing(cornerRadius: Dp, focused: Boolean): Modifier = drawWithContent {
    drawContent()
    if (!focused) return@drawWithContent
    val inset = 2.dp.toPx()
    val ringSize = Size(
        width = (size.width - inset * 2).coerceAtLeast(0f),
        height = (size.height - inset * 2).coerceAtLeast(0f),
    )
    val radius = CornerRadius(cornerRadius.toPx())
    drawRoundRect(
        color = LumaColors.FocusHalo,
        topLeft = Offset(inset, inset),
        size = ringSize,
        cornerRadius = radius,
        style = Stroke(5.dp.toPx()),
    )
    drawRoundRect(
        color = LumaColors.FocusRing,
        topLeft = Offset(inset, inset),
        size = ringSize,
        cornerRadius = radius,
        style = Stroke(LumaMetrics.FocusStroke.toPx()),
    )
}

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
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val selfFocus = focusRequester ?: remember { FocusRequester() }
    val memory = LocalDuoFocusMemory.current
    Box(
        modifier = modifier
            .focusRequester(selfFocus)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) memory?.last = selfFocus
                onFocused?.invoke(it.isFocused)
            }
            // clickable handles pointer/keyboard activation but is not a focus target in
            // this Compose version; without focusable() FocusRequester silently no-ops.
            .focusable(enabled = enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .onKeyEvent { event ->
                if (enabled && event.type == KeyEventType.KeyDown) {
                    when {
                        event.key == DuoKeys.Confirm -> {
                            onClick()
                            true
                        }
                        onNavigateKey?.invoke(event.key) == true -> true
                        else -> false
                    }
                } else {
                    false
                }
            }
            .lumaFocusRing(cornerRadius, focused && enabled),
    ) {
        content(focused && enabled)
    }
}
