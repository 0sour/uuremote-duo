package com.sour.duoremote.ui.streaming

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.webrtc.VideoTrack
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ToolTab(val label: String) {
    TOUCHPAD("触摸板"),
    INPUT("输入"),
    SHORTCUTS("快捷键"),
    DETAILS("详情"),
}

enum class InputSubTab(val label: String) {
    KEYBOARD("键盘"),
    SHORTCUTS("快捷键"),
}

enum class KbMode(val label: String) {
    CUSTOM("自制键盘"),
    SYSTEM("系统输入法"),
}

/** Which input the top screen accepts while the bottom screen is the toolkit. */
enum class ScreenInputMode(val label: String) {
    OFF("关闭"),
    TOUCH("触屏"),
    TOUCHPAD("触摸板"),
}

data class StreamEvent(
    val time: String,
    val text: String,
    val ok: Boolean = true,
)

/**
 * Activity-scoped streaming UI state shared by the Activity and Presentation.
 * Input content itself is not persisted.
 */
class StreamingUiState {
    var tab by mutableStateOf(ToolTab.TOUCHPAD)
    var inputSubTab by mutableStateOf(InputSubTab.KEYBOARD)
    var kbMode by mutableStateOf(KbMode.CUSTOM)
    var screenInput by mutableStateOf(ScreenInputMode.OFF)
    var localMenu by mutableStateOf(false)
    var localMenuIndex by mutableStateOf(0)
    /** In-stream settings drawer from the v2 design; independent of the global settings page. */
    var streamSettingsOpen by mutableStateOf(false)
    var streamSettingsCategory by mutableStateOf<String?>(null)
    /** Dedicated super-screen option page opened from the local menu. */
    var superScreenOpen by mutableStateOf(false)
    /** Dedicated remote-screen switch/orientation page opened from the local menu. */
    var screenPanelOpen by mutableStateOf(false)
    var drawerExpanded by mutableStateOf(true)
    var drawerFraction by mutableStateOf(0.42f)
    var muted by mutableStateOf(false)
    var dragLock by mutableStateOf(false)
    var cursorX by mutableStateOf(0.5f)
    var cursorY by mutableStateOf(0.5f)

    /** Sticky modifiers held on the remote keyboard (Shift/Ctrl/Alt/Win). */
    var modifiers by mutableStateOf<Set<Int>>(emptySet())
    /** The custom keyboard's Fn layer turns the number row into F1–F12. */
    var fnLayer by mutableStateOf(false)
    /** Visual Caps Lock state for the custom keyboard; the remote toggles via VK_CAPS. */
    var capsLock by mutableStateOf(false)

    val events = mutableStateListOf<StreamEvent>()

    /** 0 = tabs, 1 = page sub-row (mode chips / subtabs), 2 = body row. */
    var toolkitFocusRow by mutableStateOf(0)
    var toolkitFocusIndex by mutableStateOf(0)
    var toolkitSubIndex by mutableStateOf(0)
    var toolkitBodyIndex by mutableStateOf(0)

    /**
     * Keeps the touchpad's notion of the remote cursor in sync with direct touches on the video.
     * Without this a later touchpad click would first jump the cursor back to its stale position.
     */
    fun moveCursorTo(x: Float, y: Float) {
        cursorX = x.coerceIn(0f, 1f)
        cursorY = y.coerceIn(0f, 1f)
    }

    fun selectTab(next: ToolTab) {
        tab = next
        toolkitFocusIndex = next.ordinal
        toolkitFocusRow = 0
        toolkitSubIndex = 0
        toolkitBodyIndex = 0
        clearKeyboardState()
    }

    fun moveTab(delta: Int) {
        val values = ToolTab.entries
        selectTab(values[(tab.ordinal + delta + values.size) % values.size])
    }

    fun selectInputSubTab(next: InputSubTab) {
        inputSubTab = next
        toolkitSubIndex = next.ordinal
        toolkitBodyIndex = 0
        if (next == InputSubTab.SHORTCUTS) kbMode = KbMode.CUSTOM
    }

    fun moveInputSubTab(delta: Int) {
        val values = InputSubTab.entries
        selectInputSubTab(values[(inputSubTab.ordinal + delta + values.size) % values.size])
    }

    fun selectKbMode(next: KbMode) {
        kbMode = next
        toolkitBodyIndex = next.ordinal
        clearKeyboardState()
    }

    fun selectScreenInput(next: ScreenInputMode) {
        screenInput = next
        toolkitSubIndex = next.ordinal
    }

    fun clearKeyboardState() {
        modifiers = emptySet()
        fnLayer = false
        capsLock = false
    }

    fun subItemCount(nextTab: ToolTab = tab): Int = when (nextTab) {
        ToolTab.TOUCHPAD -> ScreenInputMode.entries.size
        ToolTab.INPUT -> InputSubTab.entries.size
        ToolTab.SHORTCUTS -> 0
        ToolTab.DETAILS -> 0
    }

    fun bodyItemCount(
        nextTab: ToolTab = tab,
        subTab: InputSubTab = inputSubTab,
    ): Int = when (nextTab) {
        ToolTab.TOUCHPAD -> 5
        ToolTab.INPUT -> when (subTab) {
            InputSubTab.KEYBOARD -> KbMode.entries.size
            InputSubTab.SHORTCUTS -> ToolkitShortcuts.size
        }

        ToolTab.SHORTCUTS -> ToolkitShortcuts.size
        ToolTab.DETAILS -> 0
    }

    fun moveToolkitFocus(delta: Int) {
        when (toolkitFocusRow) {
            0 -> {
                val values = ToolTab.entries
                tab = values[(tab.ordinal + delta + values.size) % values.size]
                toolkitFocusIndex = tab.ordinal
                toolkitSubIndex = 0
                toolkitBodyIndex = 0
                clearKeyboardState()
            }

            1 -> {
                val count = subItemCount()
                if (count > 0) toolkitSubIndex = (toolkitSubIndex + delta + count) % count
            }

            else -> {
                val count = bodyItemCount()
                if (count > 0) toolkitBodyIndex = (toolkitBodyIndex + delta + count) % count
            }
        }
    }

    /** Returns true when the vertical move was consumed. */
    fun moveToolkitRow(down: Boolean): Boolean {
        if (down) {
            return when (toolkitFocusRow) {
                0 -> when {
                    subItemCount() > 0 -> {
                        toolkitFocusRow = 1
                        toolkitSubIndex = when (tab) {
                            ToolTab.TOUCHPAD -> screenInput.ordinal
                            ToolTab.INPUT -> inputSubTab.ordinal
                            ToolTab.SHORTCUTS, ToolTab.DETAILS -> 0
                        }
                        true
                    }

                    bodyItemCount() > 0 -> {
                        toolkitFocusRow = 2
                        toolkitBodyIndex = initialBodyIndex()
                        true
                    }

                    else -> false
                }

                1 -> if (bodyItemCount() > 0) {
                    toolkitFocusRow = 2
                    toolkitBodyIndex = initialBodyIndex()
                    true
                } else {
                    false
                }

                else -> false
            }
        }
        return when (toolkitFocusRow) {
            2 -> {
                if (subItemCount() > 0) {
                    toolkitFocusRow = 1
                    toolkitSubIndex = when (tab) {
                        ToolTab.TOUCHPAD -> screenInput.ordinal
                        ToolTab.INPUT -> inputSubTab.ordinal
                        ToolTab.SHORTCUTS, ToolTab.DETAILS -> 0
                    }
                } else {
                    toolkitFocusRow = 0
                    toolkitFocusIndex = tab.ordinal
                }
                true
            }

            1 -> {
                toolkitFocusRow = 0
                toolkitFocusIndex = tab.ordinal
                true
            }

            else -> false
        }
    }

    private fun initialBodyIndex(): Int = when {
        tab == ToolTab.INPUT && inputSubTab == InputSubTab.KEYBOARD -> kbMode.ordinal
        else -> 0
    }

    /** Records a real session event shown on the details page (max 20). */
    fun logEvent(text: String, ok: Boolean = true) {
        if (events.lastOrNull()?.text == text) return
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        events.add(StreamEvent(time, text, ok))
        while (events.size > 20) events.removeAt(0)
    }

    fun resetForNewSession() {
        tab = ToolTab.TOUCHPAD
        inputSubTab = InputSubTab.KEYBOARD
        kbMode = KbMode.CUSTOM
        screenInput = ScreenInputMode.OFF
        toolkitFocusRow = 0
        toolkitFocusIndex = 0
        toolkitSubIndex = 0
        toolkitBodyIndex = 0
        localMenu = false
        localMenuIndex = 0
        streamSettingsOpen = false
        streamSettingsCategory = null
        superScreenOpen = false
        screenPanelOpen = false
        drawerExpanded = true
        dragLock = false
        muted = false
        cursorX = 0.5f
        cursorY = 0.5f
        modifiers = emptySet()
        fnLayer = false
        capsLock = false
        events.clear()
    }
}

data class StreamUiModel(
    val track: VideoTrack,
    val title: String,
    val status: String?,
    val stats: com.sour.duoremote.session.StreamStats,
)
