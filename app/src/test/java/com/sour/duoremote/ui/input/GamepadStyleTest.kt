package com.sour.duoremote.ui.input

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadStyleTest {
    @Test
    fun xboxKeepsSystemFlippedCodesAndLabels() {
        assertEquals("B", GamepadStyle.XBOX.confirmLabel)
        assertEquals("A", GamepadStyle.XBOX.backLabel)
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, GamepadStyle.XBOX.normalizeFaceKey(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, GamepadStyle.XBOX.normalizeFaceKey(KeyEvent.KEYCODE_BUTTON_B))
    }

    @Test
    fun retroSwapsFaceCodesAndLabels() {
        assertEquals("A", GamepadStyle.RETRO.confirmLabel)
        assertEquals("B", GamepadStyle.RETRO.backLabel)
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, GamepadStyle.RETRO.normalizeFaceKey(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, GamepadStyle.RETRO.normalizeFaceKey(KeyEvent.KEYCODE_BUTTON_B))
        assertEquals(KeyEvent.KEYCODE_BUTTON_Y, GamepadStyle.RETRO.normalizeFaceKey(KeyEvent.KEYCODE_BUTTON_X))
        assertEquals(KeyEvent.KEYCODE_BUTTON_X, GamepadStyle.RETRO.normalizeFaceKey(KeyEvent.KEYCODE_BUTTON_Y))
    }
}
