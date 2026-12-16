package com.sour.duoremote.ui.devices

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sour.duoremote.ui.home.DemoDevice

enum class DeviceManageAction { RENAME, REBOOT, SHUTDOWN, REMOVE }

/**
 * Activity-scoped selection and confirmation state for device management. Network mutations live
 * in [com.sour.duoremote.MainActivity]; this class only holds UI state so both the Activity and the
 * bottom Presentation show the same dialog.
 */
class DeviceManageUiState {
    var index by mutableStateOf(0)
        private set
    var action by mutableStateOf<DeviceManageAction?>(null)
        private set
    var draftName by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)

    fun selectedDevice(devices: List<DemoDevice>): DemoDevice? =
        devices.getOrNull(index)

    fun reset() {
        index = 0
        action = null
        draftName = ""
        busy = false
        error = null
        notice = null
    }

    fun select(index: Int) {
        if (index >= 0) this.index = index
    }

    fun begin(action: DeviceManageAction, name: String) {
        this.action = action
        draftName = name
        error = null
        notice = null
    }

    fun updateDraftName(value: String) {
        draftName = value
    }

    fun updateBusy(value: Boolean) {
        busy = value
    }

    fun cancelAction() {
        if (busy) return
        action = null
        draftName = ""
        error = null
    }

    fun finishAction(message: String? = null) {
        action = null
        draftName = ""
        busy = false
        error = null
        notice = message
    }

    fun failAction(message: String) {
        busy = false
        error = message
    }
}
