package com.sour.duoremote.ui.streaming

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaType
import kotlinx.coroutines.withTimeoutOrNull

internal const val VkShift = 16
internal const val VkCtrl = 17
internal const val VkAlt = 18
internal const val VkWin = 91
private const val VkBackspace = 8
private const val VkEnter = 13
private const val VkSpace = 32
private const val VkLeft = 37
private const val VkUp = 38
private const val VkRight = 39
private const val VkDown = 40
private const val VkSemicolon = 186
private const val VkEqual = 187
private const val VkComma = 188
private const val VkMinus = 189
private const val VkPeriod = 190
private const val VkSlash = 191
private const val VkBacktick = 192
private const val VkBracketLeft = 219
private const val VkBackslash = 220
private const val VkBracketRight = 221
private const val VkQuote = 222

private sealed interface KeyAction {
    data class Tap(val vk: Int) : KeyAction
    data class Modifier(val vk: Int) : KeyAction
    data class Repeat(val vk: Int) : KeyAction
    data object Fn : KeyAction
    data object Language : KeyAction
}

private data class KeySpec(
    val label: String,
    val weight: Float = 1f,
    val action: KeyAction,
    val modifier: Boolean = false,
    val fnLabel: String? = null,
    val fnVk: Int? = null,
)

/** The B 12-column PC keyboard from the v2 design. */
@Composable
fun CustomKeyboard(
    ui: StreamingUiState,
    session: SessionController,
    modifier: Modifier = Modifier,
) {
    val rows = remember(ui.fnLayer) { buildRows(ui.fnLayer) }
    androidx.compose.foundation.layout.Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                row.forEach { key ->
                    CkKey(
                        key = key,
                        active = when (val action = key.action) {
                            is KeyAction.Modifier -> action.vk in ui.modifiers
                            KeyAction.Fn -> ui.fnLayer
                            else -> false
                        },
                        onTap = {
                            when (val action = key.action) {
                                is KeyAction.Modifier -> toggleKeyboardModifier(ui, session, action.vk)
                                is KeyAction.Tap -> tapWithModifiers(ui, session, action.vk)
                                is KeyAction.Repeat -> tapWithModifiers(ui, session, action.vk)
                                KeyAction.Fn -> ui.fnLayer = !ui.fnLayer
                                KeyAction.Language -> {
                                    releaseKeyboardModifiers(ui, session)
                                    session.shortcut(listOf(VkCtrl, VkSpace))
                                }
                            }
                        },
                        repeat = key.action is KeyAction.Repeat,
                        modifier = Modifier.weight(key.weight),
                    )
                }
            }
        }
    }
}

@Composable
private fun CkKey(
    key: KeySpec,
    active: Boolean,
    onTap: () -> Unit,
    repeat: Boolean,
    modifier: Modifier,
) {
    val feedback = feedbackAction(onTap)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val on = pressed || active
    val background by animateColorAsState(
        targetValue = if (on) LumaColors.AccentSoft else LumaColors.Surface2,
        animationSpec = tween(70),
        label = "ckey-bg",
    )
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier
            .fillMaxHeight()
            .clip(shape)
            .background(background)
            .border(
                1.dp,
                if (on) LumaColors.Accent.copy(alpha = 0.55f) else LumaColors.Outline,
                shape,
            )
            .then(
                if (repeat) {
                    Modifier.keyRepeat(feedback)
                } else {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = feedback,
                    )
                },
            )
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            key.label,
            style = LumaType.bodyM.copy(
                fontSize = if (key.modifier) 10.sp else 11.sp,
                lineHeight = 14.sp,
                fontWeight = if (key.modifier) FontWeight.Normal else FontWeight.Medium,
            ),
            color = when {
                on -> LumaColors.Accent
                key.modifier -> LumaColors.Tertiary
                else -> LumaColors.Secondary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun Modifier.keyRepeat(onClick: () -> Unit): Modifier = pointerInput(onClick) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onClick()
        var nextAt = SystemClock.uptimeMillis() + viewConfiguration.longPressTimeoutMillis
        while (true) {
            val wait = (nextAt - SystemClock.uptimeMillis()).coerceAtLeast(1L)
            val event = withTimeoutOrNull(wait) { awaitPointerEvent() }
            if (event == null) {
                onClick()
                nextAt = SystemClock.uptimeMillis() + 55L
            } else {
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                change.consume()
            }
        }
    }
}

internal fun toggleKeyboardModifier(ui: StreamingUiState, session: SessionController, vk: Int) {
    if (vk in ui.modifiers) {
        ui.modifiers = ui.modifiers - vk
        session.key(vk, false)
    } else {
        ui.modifiers = ui.modifiers + vk
        session.key(vk, true)
    }
}

internal fun releaseKeyboardModifiers(ui: StreamingUiState, session: SessionController) {
    ui.modifiers.forEach { session.key(it, false) }
    ui.modifiers = emptySet()
}

internal fun tapWithModifiers(ui: StreamingUiState, session: SessionController, vk: Int) {
    session.tapKey(vk)
    releaseKeyboardModifiers(ui, session)
}

private fun buildRows(fnLayer: Boolean): List<List<KeySpec>> {
    val numberRow = if (fnLayer) {
        (1..12).map { index ->
            KeySpec("F$index", action = KeyAction.Tap(111 + index))
        }
    } else {
        listOf(
            KeySpec("1", action = KeyAction.Tap(49)),
            KeySpec("2", action = KeyAction.Tap(50)),
            KeySpec("3", action = KeyAction.Tap(51)),
            KeySpec("4", action = KeyAction.Tap(52)),
            KeySpec("5", action = KeyAction.Tap(53)),
            KeySpec("6", action = KeyAction.Tap(54)),
            KeySpec("7", action = KeyAction.Tap(55)),
            KeySpec("8", action = KeyAction.Tap(56)),
            KeySpec("9", action = KeyAction.Tap(57)),
            KeySpec("0", action = KeyAction.Tap(48)),
            KeySpec("-", action = KeyAction.Tap(VkMinus)),
            KeySpec("=", action = KeyAction.Tap(VkEqual)),
        )
    }
    return listOf(
        numberRow,
        listOf(
            KeySpec("q", action = KeyAction.Tap(81)),
            KeySpec("w", action = KeyAction.Tap(87)),
            KeySpec("e", action = KeyAction.Tap(69)),
            KeySpec("r", action = KeyAction.Tap(82)),
            KeySpec("t", action = KeyAction.Tap(84)),
            KeySpec("y", action = KeyAction.Tap(89)),
            KeySpec("u", action = KeyAction.Tap(85)),
            KeySpec("i", action = KeyAction.Tap(73)),
            KeySpec("o", action = KeyAction.Tap(79)),
            KeySpec("p", action = KeyAction.Tap(80)),
            KeySpec("[", action = KeyAction.Tap(VkBracketLeft)),
            KeySpec("]", action = KeyAction.Tap(VkBracketRight)),
        ),
        listOf(
            KeySpec("a", action = KeyAction.Tap(65)),
            KeySpec("s", action = KeyAction.Tap(83)),
            KeySpec("d", action = KeyAction.Tap(68)),
            KeySpec("f", action = KeyAction.Tap(70)),
            KeySpec("g", action = KeyAction.Tap(71)),
            KeySpec("h", action = KeyAction.Tap(72)),
            KeySpec("j", action = KeyAction.Tap(74)),
            KeySpec("k", action = KeyAction.Tap(75)),
            KeySpec("l", action = KeyAction.Tap(76)),
            KeySpec(";", action = KeyAction.Tap(VkSemicolon)),
            KeySpec("'", action = KeyAction.Tap(VkQuote)),
            KeySpec("⌫", action = KeyAction.Repeat(VkBackspace), modifier = true),
        ),
        listOf(
            KeySpec("Shift", weight = 1.5f, action = KeyAction.Modifier(VkShift), modifier = true),
            KeySpec("z", action = KeyAction.Tap(90)),
            KeySpec("x", action = KeyAction.Tap(88)),
            KeySpec("c", action = KeyAction.Tap(67)),
            KeySpec("v", action = KeyAction.Tap(86)),
            KeySpec("b", action = KeyAction.Tap(66)),
            KeySpec("n", action = KeyAction.Tap(78)),
            KeySpec("m", action = KeyAction.Tap(77)),
            KeySpec(",", action = KeyAction.Tap(VkComma)),
            KeySpec(".", action = KeyAction.Tap(VkPeriod)),
            KeySpec("/", action = KeyAction.Tap(VkSlash)),
            KeySpec("Enter", action = KeyAction.Tap(VkEnter), modifier = true),
        ),
        listOf(
            KeySpec("Fn", action = KeyAction.Fn, modifier = true),
            KeySpec("Ctrl", action = KeyAction.Modifier(VkCtrl), modifier = true),
            KeySpec("Alt", action = KeyAction.Modifier(VkAlt), modifier = true),
            KeySpec("空格", weight = 5f, action = KeyAction.Tap(VkSpace), modifier = true),
            KeySpec("←", action = KeyAction.Repeat(VkLeft), modifier = true),
            KeySpec("↑", action = KeyAction.Repeat(VkUp), modifier = true),
            KeySpec("↓", action = KeyAction.Repeat(VkDown), modifier = true),
            KeySpec("→", action = KeyAction.Repeat(VkRight), modifier = true),
            KeySpec("中/英", action = KeyAction.Language, modifier = true),
        ),
    )
}
