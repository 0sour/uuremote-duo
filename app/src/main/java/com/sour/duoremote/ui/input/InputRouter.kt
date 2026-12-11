package com.sour.duoremote.ui.input

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Matches the device's ABXY layout, not a preference: Xbox keeps the system-flipped codes,
 * Retro sends the unflipped set and is normalized here. Hints read the labels from the enum
 * so they always describe the physical buttons.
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
        faceLayout = "左 Y · 右 A · 上 X · 下 B",
        confirmLabel = "B",
        backLabel = "A",
        actionLabel = "Y",
        secondaryLabel = "X",
    ),
    RETRO(
        label = "Retro 模式",
        faceLayout = "左 X · 右 B · 上 Y · 下 A",
        confirmLabel = "A",
        backLabel = "B",
        actionLabel = "X",
        secondaryLabel = "Y",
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

    fun handleLocalKey(
        event: KeyEvent,
        onConfirm: () -> Unit,
        onBack: () -> Unit,
        onRefresh: () -> Unit,
        onAccount: () -> Unit,
        onSettings: () -> Unit,
        confirmOnB: Boolean = false,
        onDirection: (dx: Int, dy: Int) -> Unit = { _, _ -> },
    ): Boolean {
        if (event.action != KeyEvent.ACTION_UP) return false
        // Key events are normalized once at the window entry point, so this handler only sees
        // canonical Xbox keycodes. Never normalize again or Retro mode would swap twice.
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                onDirection(0, -1)
                return true
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                onDirection(0, 1)
                return true
            }

            KeyEvent.KEYCODE_DPAD_LEFT -> {
                onDirection(-1, 0)
                return true
            }

            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                onDirection(1, 0)
                return true
            }
        }
        val key = event.keyCode
        val action = if (confirmOnB) {
            when (key) {
                KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
                KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
                KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
                KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
                else -> key
            }
        } else {
            key
        }
        return when (action) {
            KeyEvent.KEYCODE_BUTTON_B -> {
                onConfirm()
                true
            }

            KeyEvent.KEYCODE_BUTTON_A -> {
                onBack()
                true
            }

            KeyEvent.KEYCODE_BUTTON_Y -> {
                onRefresh()
                true
            }

            KeyEvent.KEYCODE_BUTTON_X -> {
                onAccount()
                true
            }

            KeyEvent.KEYCODE_BUTTON_START -> {
                onSettings()
                true
            }

            else -> false
        }
    }
}
