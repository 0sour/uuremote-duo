package com.sour.duoremote.ui.input

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Matches the device firmware's system "手柄风格" (Xbox / Retro), not the physical key
 * labels: the Duo face buttons keep the same printed layout and positions in both modes
 * (Y left, X top, B bottom, A right), while Retro emits swapped face keycodes that are
 * normalized at the input entry so every screen keeps the same physical-button actions.
 */
enum class GamepadStyle(
    val label: String,
    val faceLayout: String,
    val confirmLabel: String,
    val backLabel: String,
    val actionLabel: String,
    val secondaryLabel: String,
) {
    XBOX(
        label = "Xbox 模式",
        faceLayout = "左 Y · 上 X · 下 B · 右 A",
        confirmLabel = "B",
        backLabel = "A",
        actionLabel = "Y",
        secondaryLabel = "X",
    ),
    RETRO(
        label = "Retro 模式",
        faceLayout = "左 Y · 上 X · 下 B · 右 A",
        confirmLabel = "B",
        backLabel = "A",
        actionLabel = "Y",
        secondaryLabel = "X",
    );

    /**
     * The system Xbox layout already swaps face codes on the Duo (printed B at the bottom
     * emits BUTTON_A). Retro emits the unflipped set, so only Retro is normalized here.
     */
    fun normalizeFaceKey(keyCode: Int): Int {
        if (this != RETRO) return keyCode
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
            KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
            KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
            else -> keyCode
        }
    }
}

/**
 * Entry point for local gamepad navigation.
 *
 * Actions stay on physical positions: bottom = confirm, right = back, left = refresh,
 * top = secondary action. Screen handlers always see the canonical Xbox keycodes.
 */
class InputRouter {
    var style by mutableStateOf(GamepadStyle.XBOX)

    fun normalizeFaceKey(keyCode: Int): Int = style.normalizeFaceKey(keyCode)
}
