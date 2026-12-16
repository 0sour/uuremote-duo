package com.sour.duoremote.ui.streaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingUiStateTest {

    @Test
    fun screenInputStartsOffAndResetClearsSessionState() {
        val ui = StreamingUiState()
        assertEquals(ScreenInputMode.OFF, ui.screenInput)
        ui.selectScreenInput(ScreenInputMode.TOUCHPAD)
        ui.selectKbMode(KbMode.SYSTEM)
        ui.modifiers = setOf(VkShift)
        ui.fnLayer = true
        ui.logEvent("连接建立 · 1080p · 60")

        assertEquals(ScreenInputMode.TOUCHPAD, ui.screenInput)
        assertEquals(KbMode.SYSTEM, ui.kbMode)
        assertEquals(1, ui.events.size)

        ui.resetForNewSession()
        // The persisted setting owns the input mode across sessions.
        assertEquals(ScreenInputMode.TOUCHPAD, ui.screenInput)
        assertEquals(KbMode.CUSTOM, ui.kbMode)
        assertTrue(ui.modifiers.isEmpty())
        assertFalse(ui.fnLayer)
        assertTrue(ui.events.isEmpty())
        assertEquals(ToolTab.TOUCHPAD, ui.tab)
    }

    @Test
    fun selectTabClearsKeyboardState() {
        val ui = StreamingUiState()
        ui.modifiers = setOf(VkShift)
        ui.fnLayer = true
        ui.capsLock = true
        ui.selectTab(ToolTab.INPUT)
        assertEquals(ToolTab.INPUT, ui.tab)
        assertTrue(ui.modifiers.isEmpty())
        assertFalse(ui.fnLayer)
        assertFalse(ui.capsLock)
    }

    @Test
    fun eventLogDropsAdjacentDuplicatesAndCapsAtTwenty() {
        val ui = StreamingUiState()
        ui.logEvent("事件")
        ui.logEvent("事件")
        assertEquals(1, ui.events.size)
        repeat(25) { index -> ui.logEvent("事件 $index") }
        assertEquals(20, ui.events.size)
        assertNull(ui.events.firstOrNull { it.text == "事件 0" })
    }
}
