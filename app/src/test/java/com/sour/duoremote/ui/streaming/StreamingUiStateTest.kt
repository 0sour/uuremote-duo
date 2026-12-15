package com.sour.duoremote.ui.streaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingUiStateTest {

    @Test
    fun bodyCountsMatchVisibleControls() {
        val ui = StreamingUiState()
        assertEquals(5, ui.bodyItemCount(ToolTab.TOUCHPAD))
        assertEquals(3, ui.subItemCount(ToolTab.TOUCHPAD))
        assertEquals(2, ui.bodyItemCount(ToolTab.INPUT, InputSubTab.KEYBOARD))
        assertEquals(6, ui.bodyItemCount(ToolTab.INPUT, InputSubTab.SHORTCUTS))
        assertEquals(6, ui.bodyItemCount(ToolTab.SHORTCUTS))
        assertEquals(4, ToolTab.entries.size)
        assertEquals(0, ui.bodyItemCount(ToolTab.DETAILS))
        assertEquals(2, ui.subItemCount(ToolTab.INPUT))
        assertEquals(0, ui.subItemCount(ToolTab.SHORTCUTS))
        assertEquals(0, ui.subItemCount(ToolTab.DETAILS))
    }

    @Test
    fun tabRowWrapsAndRowsAreThreeLevels() {
        val ui = StreamingUiState()
        ui.moveToolkitFocus(-1)
        assertEquals(ToolTab.DETAILS.ordinal, ui.toolkitFocusIndex)
        ui.moveToolkitFocus(1)
        assertEquals(ToolTab.TOUCHPAD.ordinal, ui.toolkitFocusIndex)

        assertTrue(ui.moveToolkitRow(down = true))
        assertEquals(1, ui.toolkitFocusRow)
        assertEquals(0, ui.toolkitSubIndex)

        assertTrue(ui.moveToolkitRow(down = true))
        assertEquals(2, ui.toolkitFocusRow)
        assertEquals(0, ui.toolkitBodyIndex)

        ui.moveToolkitFocus(-1)
        assertEquals(4, ui.toolkitBodyIndex)
        ui.moveToolkitFocus(1)
        assertEquals(0, ui.toolkitBodyIndex)

        assertTrue(ui.moveToolkitRow(down = false))
        assertEquals(1, ui.toolkitFocusRow)
        assertTrue(ui.moveToolkitRow(down = false))
        assertEquals(0, ui.toolkitFocusRow)
        assertEquals(ToolTab.TOUCHPAD.ordinal, ui.toolkitFocusIndex)
    }

    @Test
    fun detailsPageIsReadOnly() {
        val ui = StreamingUiState()
        ui.selectTab(ToolTab.DETAILS)
        assertFalse(ui.moveToolkitRow(down = true))
        assertEquals(0, ui.toolkitFocusRow)
    }

    @Test
    fun shortcutsIsATopLevelPage() {
        val ui = StreamingUiState()
        ui.selectTab(ToolTab.SHORTCUTS)
        assertEquals(0, ui.subItemCount())
        assertEquals(6, ui.bodyItemCount())
        assertTrue(ui.moveToolkitRow(down = true))
        assertEquals(2, ui.toolkitFocusRow)
        assertEquals(0, ui.toolkitBodyIndex)
    }

    @Test
    fun inputTabUsesKeyboardAndShortcutRows() {
        val ui = StreamingUiState()
        ui.selectTab(ToolTab.INPUT)
        assertTrue(ui.moveToolkitRow(down = true))
        assertEquals(1, ui.toolkitFocusRow)
        assertEquals(2, ui.subItemCount())

        ui.moveInputSubTab(1)
        assertEquals(InputSubTab.SHORTCUTS, ui.inputSubTab)
        assertEquals(6, ui.bodyItemCount())

        assertTrue(ui.moveToolkitRow(down = true))
        assertEquals(2, ui.toolkitFocusRow)
        assertEquals(6, ui.bodyItemCount())
    }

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
        assertEquals(ScreenInputMode.OFF, ui.screenInput)
        assertEquals(KbMode.CUSTOM, ui.kbMode)
        assertEquals(InputSubTab.KEYBOARD, ui.inputSubTab)
        assertTrue(ui.modifiers.isEmpty())
        assertFalse(ui.fnLayer)
        assertTrue(ui.events.isEmpty())
        assertEquals(ToolTab.TOUCHPAD, ui.tab)
        assertEquals(0, ui.toolkitFocusRow)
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
