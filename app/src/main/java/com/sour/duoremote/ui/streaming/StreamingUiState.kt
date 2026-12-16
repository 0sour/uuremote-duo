package com.sour.duoremote.ui.streaming

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ToolTab(val label: String) {
    TOUCHPAD("触摸板"),
    INPUT("输入"),
    SHORTCUTS("快捷键"),
    DETAILS("详情"),
}

enum class KbMode(val label: String) {
    CUSTOM("自制键盘"),
    SYSTEM("系统输入法"),
}

/** Which input the top screen accepts while the bottom screen is the toolkit. */
enum class ScreenInputMode(val storage: String, val label: String) {
    OFF("off", "关闭"),
    TOUCH("touch", "触屏"),
    TOUCHPAD("touchpad", "触摸板");

    companion object {
        fun fromStorage(value: String?): ScreenInputMode =
            entries.firstOrNull { it.storage == value } ?: OFF
    }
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
    var kbMode by mutableStateOf(KbMode.CUSTOM)
    var screenInput by mutableStateOf(ScreenInputMode.OFF)
    var localMenu by mutableStateOf(false)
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
        clearKeyboardState()
    }

    fun selectKbMode(next: KbMode) {
        kbMode = next
        clearKeyboardState()
    }

    fun selectScreenInput(next: ScreenInputMode) {
        screenInput = next
    }

    fun clearKeyboardState() {
        modifiers = emptySet()
        fnLayer = false
        capsLock = false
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
        kbMode = KbMode.CUSTOM
        localMenu = false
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
