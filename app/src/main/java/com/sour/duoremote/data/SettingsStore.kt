package com.sour.duoremote.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sour.duoremote.ui.host.ScreenMode
import com.sour.duoremote.ui.host.SingleHost
import com.sour.duoremote.ui.input.GamepadStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

data class DuoSettings(
    val screenMode: ScreenMode = ScreenMode.AUTO,
    val singleHost: SingleHost = SingleHost.AUTO,
    val resolution: String = "1920x1080",
    val fps: Int = 60,
    val quality: String = "hd",
    val bitrateMbps: Int = 0,
    /** Preferred video codec: h264 (default/fallback) or h265 (HEVC). */
    val codec: String = "h264",
    /** Request 4:4:4 chroma (true color) from the host encoder. */
    val trueColor: Boolean = false,
    /** Request 10-bit HDR capture from the host encoder. */
    val hdr: Boolean = false,
    /** Check the update manifest silently on app start. */
    val autoCheckUpdate: Boolean = true,
    val videoScale: String = "fit",
    val audio: Boolean = true,
    val autoReconnect: Boolean = true,
    val gamepadStyle: GamepadStyle = GamepadStyle.XBOX,
    val gamepadPassthrough: Boolean = true,
    /** off / desktop / fps / emulator; see GamepadEmulationMode. */
    val gamepadEmulation: String = "off",
    val vibration: Boolean = true,
    val gamepadDeadzone: Float = 0.16f,
    val invertLeftY: Boolean = false,
    val invertRightY: Boolean = false,
    val clipboardSync: Boolean = false,
    val viewOnly: Boolean = false,
    /** Ask the host to lock the desktop when this remote session ends. */
    val lockOnDisconnect: Boolean = false,
    val hapticFeedback: Boolean = true,
    val soundFeedback: Boolean = false,
    /** Keep both panels awake while a remote video track is active. */
    val keepScreenOn: Boolean = true,
    /** Three-finger tap on the touchpad opens the on-screen keyboard. */
    val threeFingerKeyboard: Boolean = true,
    val touchpadSensitivity: Float = 1.0f,
    val directTouch: Boolean = false,
    val theme: String = "dark",
    val focusRingStyle: String = "white",
    val diagnostics: Boolean = false,
    /** Enter Android picture-in-picture when a single-screen stream is backgrounded. */
    val pipOnBackground: Boolean = true,
    /** Home/device-manager ordering: online / name / recent. */
    val deviceSort: String = "online",
    /** Comma-separated recent device ids, newest first. */
    val recentDeviceIds: String = "",
    /** Super screen defaults: follow / 1920x1080 / 2560x1440 / 3840x2160. */
    val superScreenResolution: String = "follow",
    val superScreenScale: Int = 100,
    /** Remote screen display orientation: auto / landscape / portrait. */
    val screenOrientation: String = "auto",
)

/** Local video rotation in degrees; "auto"/"0" = 0, legacy "portrait" = 90. */
fun localVideoRotation(value: String): Int = when (value) {
    "90", "portrait" -> 90
    "180" -> 180
    "270" -> 270
    else -> 0
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "duo_settings")

class SettingsStore(private val context: Context) {

    val settings: Flow<DuoSettings> = context.settingsDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            DuoSettings(
                screenMode = prefs[KEY_SCREEN_MODE].toScreenMode(),
                singleHost = prefs[KEY_SINGLE_HOST].toSingleHost(),
                resolution = prefs[KEY_RESOLUTION] ?: "1920x1080",
                fps = prefs[KEY_FPS] ?: 60,
                quality = prefs[KEY_QUALITY] ?: "hd",
                bitrateMbps = prefs[KEY_BITRATE] ?: 0,
                codec = prefs[KEY_CODEC] ?: "h264",
                trueColor = prefs[KEY_TRUE_COLOR] ?: false,
                hdr = prefs[KEY_HDR] ?: false,
                autoCheckUpdate = prefs[KEY_AUTO_CHECK_UPDATE] ?: true,
                videoScale = prefs[KEY_VIDEO_SCALE] ?: "fit",
                audio = prefs[KEY_AUDIO] ?: true,
                autoReconnect = prefs[KEY_AUTO_RECONNECT] ?: true,
                gamepadStyle = prefs[KEY_GAMEPAD_STYLE].toGamepadStyle(),
                // Streaming always uses direct gamepad passthrough; old local-operation
                // and emulation values are ignored so a stale preference cannot dead-lock input.
                gamepadPassthrough = true,
                gamepadEmulation = "off",
                vibration = prefs[KEY_VIBRATION] ?: true,
                gamepadDeadzone = prefs[KEY_GAMEPAD_DEADZONE] ?: 0.16f,
                invertLeftY = prefs[KEY_INVERT_LEFT_Y] ?: false,
                invertRightY = prefs[KEY_INVERT_RIGHT_Y] ?: false,
                clipboardSync = prefs[KEY_CLIPBOARD_SYNC] ?: false,
                viewOnly = prefs[KEY_VIEW_ONLY] ?: false,
                lockOnDisconnect = prefs[KEY_LOCK_ON_DISCONNECT] ?: false,
                hapticFeedback = prefs[KEY_HAPTIC] ?: true,
                soundFeedback = prefs[KEY_SOUND] ?: false,
                keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: true,
                threeFingerKeyboard = prefs[KEY_THREE_FINGER] ?: true,
                touchpadSensitivity = prefs[KEY_TOUCHPAD_SENSITIVITY] ?: 1.0f,
                directTouch = prefs[KEY_DIRECT_TOUCH] ?: false,
                theme = prefs[KEY_THEME] ?: "dark",
                focusRingStyle = prefs[KEY_FOCUS_RING] ?: "white",
                diagnostics = prefs[KEY_DIAGNOSTICS] ?: false,
                pipOnBackground = prefs[KEY_PIP_ON_BACKGROUND] ?: true,
                deviceSort = prefs[KEY_DEVICE_SORT] ?: "online",
                recentDeviceIds = prefs[KEY_RECENT_DEVICE_IDS].orEmpty(),
                superScreenResolution = prefs[KEY_SUPER_RESOLUTION] ?: "follow",
                superScreenScale = prefs[KEY_SUPER_SCALE] ?: 100,
                screenOrientation = prefs[KEY_SCREEN_ORIENTATION] ?: "auto",
            )
        }

    suspend fun save(settings: DuoSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_SCREEN_MODE] = settings.screenMode.name
            prefs[KEY_SINGLE_HOST] = settings.singleHost.name
            prefs[KEY_RESOLUTION] = settings.resolution
            prefs[KEY_FPS] = settings.fps
            prefs[KEY_QUALITY] = settings.quality
            prefs[KEY_BITRATE] = settings.bitrateMbps
            prefs[KEY_CODEC] = if (settings.codec == "h265") "h265" else "h264"
            prefs[KEY_TRUE_COLOR] = settings.trueColor
            prefs[KEY_HDR] = settings.hdr
            prefs[KEY_AUTO_CHECK_UPDATE] = settings.autoCheckUpdate
            prefs[KEY_VIDEO_SCALE] = settings.videoScale
            prefs[KEY_AUDIO] = settings.audio
            prefs[KEY_AUTO_RECONNECT] = settings.autoReconnect
            prefs[KEY_GAMEPAD_STYLE] = settings.gamepadStyle.name
            prefs[KEY_GAMEPAD_PASSTHROUGH] = true
            prefs[KEY_GAMEPAD_EMULATION] = "off"
            prefs[KEY_VIBRATION] = settings.vibration
            prefs[KEY_GAMEPAD_DEADZONE] = settings.gamepadDeadzone.coerceIn(0f, 0.9f)
            prefs[KEY_INVERT_LEFT_Y] = settings.invertLeftY
            prefs[KEY_INVERT_RIGHT_Y] = settings.invertRightY
            prefs[KEY_CLIPBOARD_SYNC] = settings.clipboardSync
            prefs[KEY_VIEW_ONLY] = settings.viewOnly
            prefs[KEY_LOCK_ON_DISCONNECT] = settings.lockOnDisconnect
            prefs[KEY_HAPTIC] = settings.hapticFeedback
            prefs[KEY_SOUND] = settings.soundFeedback
            prefs[KEY_KEEP_SCREEN_ON] = settings.keepScreenOn
            prefs[KEY_THREE_FINGER] = settings.threeFingerKeyboard
            prefs[KEY_TOUCHPAD_SENSITIVITY] = settings.touchpadSensitivity.coerceIn(0.4f, 2.5f)
            prefs[KEY_DIRECT_TOUCH] = settings.directTouch
            prefs[KEY_THEME] = settings.theme
            prefs[KEY_FOCUS_RING] = settings.focusRingStyle
            prefs[KEY_DIAGNOSTICS] = settings.diagnostics
            prefs[KEY_PIP_ON_BACKGROUND] = settings.pipOnBackground
            prefs[KEY_DEVICE_SORT] = settings.deviceSort
            prefs[KEY_RECENT_DEVICE_IDS] = settings.recentDeviceIds
            prefs[KEY_SUPER_RESOLUTION] = settings.superScreenResolution
            prefs[KEY_SUPER_SCALE] = settings.superScreenScale
            prefs[KEY_SCREEN_ORIENTATION] = settings.screenOrientation
        }
    }

    suspend fun setScreenMode(mode: ScreenMode) {
        context.settingsDataStore.edit { it[KEY_SCREEN_MODE] = mode.name }
    }

    suspend fun setSingleHost(host: SingleHost) {
        context.settingsDataStore.edit { it[KEY_SINGLE_HOST] = host.name }
    }

    suspend fun setPlayback(resolution: String, fps: Int, quality: String) {
        context.settingsDataStore.edit {
            it[KEY_RESOLUTION] = resolution
            it[KEY_FPS] = fps
            it[KEY_QUALITY] = quality
        }
    }

    suspend fun setAudio(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUDIO] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUTO_RECONNECT] = enabled }
    }

    suspend fun setGamepad(style: GamepadStyle, passthrough: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_GAMEPAD_STYLE] = style.name
            it[KEY_GAMEPAD_PASSTHROUGH] = passthrough
        }
    }

    suspend fun setTouchpadSensitivity(value: Float) {
        context.settingsDataStore.edit { it[KEY_TOUCHPAD_SENSITIVITY] = value.coerceIn(0.4f, 2.5f) }
    }

    private fun String?.toScreenMode(): ScreenMode =
        runCatching { ScreenMode.valueOf(this ?: "") }.getOrDefault(ScreenMode.AUTO)

    private fun String?.toSingleHost(): SingleHost =
        runCatching { SingleHost.valueOf(this ?: "") }.getOrDefault(SingleHost.AUTO)

    private fun String?.toGamepadStyle(): GamepadStyle = when (this) {
        "NORMAL" -> GamepadStyle.XBOX // legacy value
        else -> runCatching { GamepadStyle.valueOf(this ?: "") }.getOrDefault(GamepadStyle.XBOX)
    }

    private companion object {
        val KEY_SCREEN_MODE = stringPreferencesKey("screen_mode")
        val KEY_SINGLE_HOST = stringPreferencesKey("single_host")
        val KEY_RESOLUTION = stringPreferencesKey("resolution")
        val KEY_FPS = intPreferencesKey("fps")
        val KEY_QUALITY = stringPreferencesKey("quality")
        val KEY_BITRATE = intPreferencesKey("bitrate_mbps")
        val KEY_CODEC = stringPreferencesKey("video_codec")
        val KEY_TRUE_COLOR = booleanPreferencesKey("true_color")
        val KEY_HDR = booleanPreferencesKey("hdr")
        val KEY_AUTO_CHECK_UPDATE = booleanPreferencesKey("auto_check_update")
        val KEY_VIDEO_SCALE = stringPreferencesKey("video_scale")
        val KEY_AUDIO = booleanPreferencesKey("audio")
        val KEY_AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val KEY_GAMEPAD_STYLE = stringPreferencesKey("gamepad_style")
        val KEY_GAMEPAD_PASSTHROUGH = booleanPreferencesKey("gamepad_passthrough")
        val KEY_GAMEPAD_EMULATION = stringPreferencesKey("gamepad_emulation")
        val KEY_VIBRATION = booleanPreferencesKey("vibration")
        val KEY_GAMEPAD_DEADZONE = floatPreferencesKey("gamepad_deadzone")
        val KEY_INVERT_LEFT_Y = booleanPreferencesKey("invert_left_y")
        val KEY_INVERT_RIGHT_Y = booleanPreferencesKey("invert_right_y")
        val KEY_CLIPBOARD_SYNC = booleanPreferencesKey("clipboard_sync")
        val KEY_VIEW_ONLY = booleanPreferencesKey("view_only")
        val KEY_LOCK_ON_DISCONNECT = booleanPreferencesKey("lock_on_disconnect")
        val KEY_HAPTIC = booleanPreferencesKey("haptic_feedback")
        val KEY_SOUND = booleanPreferencesKey("sound_feedback")
        val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val KEY_THREE_FINGER = booleanPreferencesKey("three_finger_keyboard")
        val KEY_TOUCHPAD_SENSITIVITY = floatPreferencesKey("touchpad_sensitivity")
        val KEY_DIRECT_TOUCH = booleanPreferencesKey("direct_touch")
        val KEY_THEME = stringPreferencesKey("theme")
        val KEY_FOCUS_RING = stringPreferencesKey("focus_ring")
        val KEY_DIAGNOSTICS = booleanPreferencesKey("diagnostics")
        val KEY_PIP_ON_BACKGROUND = booleanPreferencesKey("pip_on_background")
        val KEY_DEVICE_SORT = stringPreferencesKey("device_sort")
        val KEY_RECENT_DEVICE_IDS = stringPreferencesKey("recent_device_ids")
        val KEY_SUPER_RESOLUTION = stringPreferencesKey("super_screen_resolution")
        val KEY_SUPER_SCALE = intPreferencesKey("super_screen_scale")
        val KEY_SCREEN_ORIENTATION = stringPreferencesKey("screen_orientation")
    }
}
