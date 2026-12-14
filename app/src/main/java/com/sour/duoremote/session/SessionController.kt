package com.sour.duoremote.session

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sour.duoremote.protocol.api.ErrorText
import com.sour.duoremote.protocol.api.UuApiClient
import com.sour.duoremote.protocol.file.FileTransferCodec
import com.sour.duoremote.protocol.file.FileInfo
import com.sour.duoremote.protocol.proto.CaptureChange
import com.sour.duoremote.protocol.proto.CaptureChangeCodec
import com.sour.duoremote.protocol.proto.CaptureSettingSyncCodec
import com.sour.duoremote.protocol.proto.ConnectOptions
import com.sour.duoremote.protocol.proto.ClipboardCodec
import com.sour.duoremote.protocol.proto.CursorMessage
import com.sour.duoremote.protocol.proto.CursorShapeCodec
import com.sour.duoremote.protocol.proto.FeatureFlags
import com.sour.duoremote.protocol.proto.MainFieldProbe
import com.sour.duoremote.protocol.proto.ProtoWriter
import com.sour.duoremote.protocol.proto.RemoteSettingsCodec
import com.sour.duoremote.protocol.proto.ReportErrorCodec
import com.sour.duoremote.protocol.proto.ScreenSourcesCodec
import com.sour.duoremote.protocol.proto.SendToRom
import com.sour.duoremote.protocol.proto.SystemStateCodec
import com.sour.duoremote.protocol.rtc.UuRtcClient
import com.sour.duoremote.protocol.signaling.SignalingClient
import com.sour.duoremote.protocol.signaling.SignalingEndpoint
import com.sour.duoremote.protocol.signaling.SoacCodec
import com.sour.duoremote.ui.input.EmulatedAction
import com.sour.duoremote.ui.input.GamepadEmulation
import com.sour.duoremote.ui.input.GamepadEmulationMode
import com.sour.duoremote.ui.input.GamepadMapper
import com.sour.duoremote.ui.input.GamepadState
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.webrtc.DataChannel
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

enum class SessionStage {
    IDLE,
    JOINING,
    SIGNALING,
    NEGOTIATING,
    CONNECTING,
    CHANNEL_READY,
    FAILED,
}

data class StreamStats(
    val fps: Double = 0.0,
    val width: Int = 0,
    val height: Int = 0,
    val bitrateMbps: Double = 0.0,
    val rttMs: Double = 0.0,
    val decodeMs: Double = 0.0,
    val jitterMs: Double = 0.0,
    val jitterBufferMs: Double = 0.0,
    val freezeCount: Long = 0,
    val freezeMs: Double = 0.0,
    val packetsLost: Long = 0,
    val packetsReceived: Long = 0,
    val droppedFrames: Long = 0,
    val firstFrameMs: Long = -1L,
    val codec: String? = null,
    val elapsedSeconds: Long = 0,
)

/** One contact in a [SessionController.touchNative] snapshot; coordinates are 0..1. */
data class NativeTouchPoint(
    val id: Int,
    val x: Float,
    val y: Float,
)

/** A host cursor bitmap positioned by its hotspot, in bitmap pixels. */
data class RemoteCursorShape(
    val bitmap: Bitmap,
    val hotspotX: Int,
    val hotspotY: Int,
)

/** One upload item; the stream is opened lazily when the batch reaches this file. */
data class UploadSource(
    val name: String,
    val size: Long,
    val modifiedTime: Long,
    val open: () -> InputStream?,
    /** Per-file remote directory; blank falls back to the batch directory. */
    val remoteDir: String = "",
)

/** One download item; the local file is created lazily when the batch reaches this file. */
data class DownloadSource(
    val remotePath: String,
    val name: String,
    val size: Long,
    val openOutput: () -> DownloadTarget?,
)

data class DownloadTarget(
    val stream: OutputStream,
    val abort: () -> Unit,
)

/**
 * Activity-scoped orchestration for one remote-control attempt.
 *
 * M2 currently establishes the full signaling/RTC path and exposes the remote
 * video track plus data channels. The video renderer and input layer consume
 * these in the next steps.
 */
class SessionController(
    context: Context,
    private val api: UuApiClient,
    private val scope: CoroutineScope,
    /**
     * Resolved on first connect. Creating the process EGL context during Activity startup
     * blocked the first frame; it is only needed once a remote video channel is granted.
     */
    private val eglContext: () -> EglBase.Context,
) {
    var stage by mutableStateOf(SessionStage.IDLE)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var videoTrack by mutableStateOf<VideoTrack?>(null)
        private set
    var stats by mutableStateOf(StreamStats())
        private set
    var cursorShape by mutableStateOf<RemoteCursorShape?>(null)
        private set
    var fileState by mutableStateOf(FileTransferState())
        private set
    val dataChannels = LinkedHashMap<String, DataChannel>()
    private val heldKeys = LinkedHashSet<Int>()
    private val heldMouseButtons = LinkedHashSet<Int>()
    private val mouseMoveLock = Any()
    private var mouseMoveX = 0f
    private var mouseMoveY = 0f
    private var mouseMoveDirty = false
    private var mouseMoveJob: Job? = null
    private val touchSeq = AtomicLong(1)
    private var cursorShapeJob: Job? = null
    private var cursorShapeGeneration = 0
    private var cursorShapeHash = 0
    private var statsJob: Job? = null
    private var statsStartedAt = 0L
    private var firstFrameMs = -1L
    private var lastBytes = 0L
    private var lastFrames = 0L
    private var lastStatsAt = 0L
    private val statsLock = Any()

    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Vibrator::class.java)
    }
    private val clipboardManager: ClipboardManager? =
        appContext.getSystemService(ClipboardManager::class.java)
    private var generation = 0
    private var connectJob: Job? = null
    private var signaling: SignalingClient? = null
    private var rtc: UuRtcClient? = null
    private var roomIceServers: JsonArray? = null
    private var remoteClientId: String? = null
    private var iceId: String? = null
    private var appControlId: String? = null
    private var closing = false
    private val earlySoac = ArrayDeque<JsonObject>()
    /**
     * True once the host answered the FTP handshake. File listing/transfers fail before
     * this, so the shell waits for it before opening the file page after auto-connect.
     */
    var protocolReady by mutableStateOf(false)
        private set
    private var handshakeJob: Job? = null
    private var protocolSequence = 1L
    private var controlRequestId = 1000L
    private val pendingControlRpcs = ConcurrentHashMap.newKeySet<Long>()
    /** Touch mode lets the host composite the real pointer; touchpad mode hides it and draws locally. */
    private var hostCursorCaptureRequested = true
    private var hostCursorCaptureApplied: Boolean? = null
    private var cursorSettingJob: Job? = null
    @Volatile
    private var lastVideoFrameAt = 0L
    private var lastCaptureRestartAt = 0L
    private var lastCaptureType = Int.MIN_VALUE
    private var stallJob: Job? = null
    private var uploadBatch: List<UploadSource>? = null
    private var uploadBatchDir: String? = null
    private var downloadBatch: List<DownloadSource>? = null
    private var batchCursor = 0
    private val fileTransfer = FileTransferEngine(
        send = { bytes -> rtc?.sendProtobufText(UuRtcClient.TEXT_CHANNEL, bytes) == true },
        onState = { next ->
            scope.launch(Dispatchers.Main.immediate) { onFileTransferState(next) }
        },
        now = { System.currentTimeMillis() },
    )

    init {
        scope.launch {
            while (isActive) {
                delay(2000)
                fileTransfer.tick()
            }
        }
    }

    private var gamepadPassthrough = true
    private var gamepadVibration = true
    private var gamepadDeadzone = GamepadState.DEADZONE
    private var invertLeftY = false
    private var invertRightY = false
    private var autoReconnect = true
    private var gamepadActive = false
    private var gamepadSuppressed = false
    private var gamepadState = GamepadState()
    private var gamepadSent: GamepadState? = null
    private var gamepadSentAt = 0L
    private var gamepadJob: Job? = null
    private var gamepadEmulationMode = GamepadEmulationMode.OFF
    private var gamepadEmulation = GamepadEmulation(GamepadEmulationMode.OFF)
    private var reconnectAttempts = 0
    private var reconnectJob: Job? = null
    private var disconnectJob: Job? = null
    private var lastDeviceId: String? = null
    private var lastOptions: ByteArray? = null
    private var lastStreamerData = ""
    private var userClosing = false
    private var rumbleAmplitude = -1
    private var clipboardSync = false
    private var viewOnly = false
    private var clipboardListening = false
    private var ignoreClipboardChange = false
    private var lastClipboardText: String? = null
    private var clipboardRequestId = 1L
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        onLocalClipboardChanged()
    }

    fun connect(
        deviceId: String,
        options: ByteArray = ConnectOptions.encode(),
        streamerData: String = "",
    ) {
        lastDeviceId = deviceId
        lastOptions = options
        lastStreamerData = streamerData
        OpsTrace.start(appContext)
        reconnectAttempts = 0
        userClosing = false
        gamepadSuppressed = false
        reconnectJob?.cancel()
        reconnectJob = null
        startConnect()
    }

    private fun startConnect() {
        val deviceId = lastDeviceId ?: return
        resetCursorShape()
        stopGamepad()
        stopClipboard()
        lastClipboardText = null
        ignoreClipboardChange = false
        releaseAllInput()
        reconnectJob?.cancel()
        reconnectJob = null
        disconnectJob?.cancel()
        disconnectJob = null
        closing = true
        generation++
        connectJob?.cancel()
        connectJob = null
        stopStats()
        protocolReady = false
        protocolSequence = 1L
        controlRequestId = 1000L
        pendingControlRpcs.clear()
        hostCursorCaptureApplied = null
        cursorSettingJob?.cancel()
        cursorSettingJob = null
        handshakeJob?.cancel()
        handshakeJob = null
        clearTransferBatch()
        fileTransfer.reset()
        signaling?.close()
        signaling = null
        rtc?.close()
        rtc = null
        videoTrack = null
        dataChannels.clear()
        earlySoac.clear()
        remoteClientId = null
        iceId = null
        appControlId = null
        closing = false
        val run = generation
        setState(SessionStage.JOINING, "正在加入远控房间…")
        connectJob = scope.launch {
            try {
                val room = withContext(Dispatchers.IO) { api.joinRoom(deviceId) }
                if (run != generation) return@launch
                roomIceServers = room.iceServers
                val endpoint = SignalingEndpoint.fromRoom(room.raw)
                val client = SignalingClient(signalingListener(run))
                signaling = client
                setState(SessionStage.SIGNALING, "正在连接信令服务器…")
                client.open(endpoint, room.token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (run == generation) fail(e)
            }
        }
    }

    fun disconnect() {
        userClosing = true
        reconnectAttempts = 0
        reconnectJob?.cancel()
        reconnectJob = null
        disconnectJob?.cancel()
        disconnectJob = null
        lastDeviceId = null
        lastOptions = null
        resetCursorShape()
        OpsTrace.stop()
        stopGamepad()
        stopClipboard()
        releaseAllInput()
        closing = true
        generation++
        connectJob?.cancel()
        connectJob = null
        stopStats()
        protocolReady = false
        protocolSequence = 1L
        controlRequestId = 1000L
        pendingControlRpcs.clear()
        hostCursorCaptureApplied = null
        cursorSettingJob?.cancel()
        cursorSettingJob = null
        handshakeJob?.cancel()
        handshakeJob = null
        clearTransferBatch()
        fileTransfer.reset()
        signaling?.close()
        signaling = null
        rtc?.close()
        rtc = null
        videoTrack = null
        dataChannels.clear()
        earlySoac.clear()
        setState(SessionStage.IDLE, null)
    }

    /**
     * Applies settings that affect a live session. `gamepadPassthrough=false` sends a zero
     * update plus `gpd_disconnect` before returning control to the local UI.
     */
    fun configure(
        gamepadPassthrough: Boolean,
        gamepadVibration: Boolean,
        autoReconnect: Boolean,
        clipboardSync: Boolean,
        gamepadDeadzone: Float,
        invertLeftY: Boolean,
        invertRightY: Boolean,
        viewOnly: Boolean,
        gamepadEmulation: String = "off",
    ) {
        val emulationMode = GamepadEmulationMode.fromStorage(gamepadEmulation)
        val emulationChanged = this.gamepadEmulationMode != emulationMode
        val passthroughChanged = this.gamepadPassthrough != gamepadPassthrough
        val clipboardChanged = this.clipboardSync != clipboardSync
        val viewOnlyChanged = this.viewOnly != viewOnly
        if (viewOnly && !this.viewOnly) {
            // Enabling view-only must not leave a held key/button/pad sample on the host.
            releaseAllInput()
            clearTransferBatch()
            fileTransfer.cancel()
        }
        this.gamepadPassthrough = gamepadPassthrough
        this.gamepadVibration = gamepadVibration
        this.autoReconnect = autoReconnect
        this.clipboardSync = clipboardSync
        this.viewOnly = viewOnly
        this.gamepadDeadzone = gamepadDeadzone.coerceIn(0f, 0.9f)
        this.invertLeftY = invertLeftY
        this.invertRightY = invertRightY
        if (emulationChanged) {
            applyEmulated(this.gamepadEmulation.releaseAll())
            this.gamepadEmulationMode = emulationMode
            this.gamepadEmulation = GamepadEmulation(emulationMode)
            if (emulationMode != GamepadEmulationMode.OFF) {
                stopGamepad()
            } else if (gamepadPassthrough && !viewOnly && !gamepadSuppressed) {
                startGamepad()
            }
        }
        if (passthroughChanged) {
            if (gamepadPassthrough && !viewOnly) startGamepad() else stopGamepad()
        }
        if (viewOnlyChanged) {
            if (viewOnly) {
                stopGamepad()
            } else if (gamepadPassthrough && !gamepadSuppressed) {
                startGamepad()
            }
        }
        if (!gamepadVibration) cancelRumble()
        if (clipboardChanged || viewOnlyChanged) {
            if (clipboardSync && !viewOnly) maybeStartClipboard() else stopClipboard()
        }
    }

    /** True while a menu/IME/settings overlay owns input: releases keys and disconnects the pad. */
    fun setInputSuppressed(suppressed: Boolean) {
        if (gamepadSuppressed == suppressed) return
        gamepadSuppressed = suppressed
        if (suppressed) {
            releaseAllInput()
            stopGamepad()
        } else if (gamepadPassthrough && !viewOnly) {
            startGamepad()
        }
    }

    /**
     * The host can composite its real pointer into the video. Only enable it in direct-touch
     * mode: in touchpad mode the client draws a local pointer, and showing both produces two
     * cursors at different positions.
     */
    fun setHostCursorCapture(enabled: Boolean) {
        if (hostCursorCaptureRequested == enabled && hostCursorCaptureApplied == enabled) return
        hostCursorCaptureRequested = enabled
        if (rtc != null) {
            sendHostCursorCapture(enabled, "mode_change")
        }
    }

    fun listFiles(path: String = fileState.path) {
        if (viewOnly) return
        fileTransfer.list(path)
    }

    fun uploadFile(
        name: String,
        size: Long,
        modifiedTime: Long,
        input: InputStream,
        remoteDir: String = fileState.path,
    ): Boolean {
        if (viewOnly) {
            runCatching { input.close() }
            return false
        }
        if (uploadBatch != null || downloadBatch != null) {
            runCatching { input.close() }
            fileState = fileState.copy(error = "请先等待当前批量传输结束")
            return false
        }
        return fileTransfer.upload(name, size, modifiedTime, input, remoteDir)
    }

    fun downloadFile(
        remotePath: String,
        name: String,
        size: Long,
        output: OutputStream,
    ): Boolean {
        if (viewOnly) {
            runCatching { output.close() }
            return false
        }
        if (uploadBatch != null || downloadBatch != null) {
            runCatching { output.close() }
            fileState = fileState.copy(error = "请先等待当前批量传输结束")
            return false
        }
        return fileTransfer.download(remotePath, name, size, output)
    }

    /**
     * Queues multiple files into one remote directory. Files are opened one at a time so a large
     * batch does not keep dozens of descriptors alive; the next file starts after the host accepts
     * the previous one.
     */
    fun uploadFiles(sources: List<UploadSource>, remoteDir: String = fileState.path): Boolean {
        if (viewOnly || sources.isEmpty()) return false
        if (hasActiveTransfer() || uploadBatch != null || downloadBatch != null) {
            fileState = fileState.copy(error = "请先等待当前传输结束")
            return false
        }
        uploadBatch = sources
        uploadBatchDir = remoteDir
        downloadBatch = null
        batchCursor = 0
        startNextUpload()
        return true
    }

    /** Queues multiple remote files into local targets chosen by [DownloadSource.openOutput]. */
    fun downloadFiles(sources: List<DownloadSource>): Boolean {
        if (viewOnly || sources.isEmpty()) return false
        if (hasActiveTransfer() || uploadBatch != null || downloadBatch != null) {
            fileState = fileState.copy(error = "请先等待当前传输结束")
            return false
        }
        downloadBatch = sources
        uploadBatch = null
        batchCursor = 0
        startNextDownload()
        return true
    }

    /**
     * Creates a chain of remote folders before an upload. Each target is a full remote path;
     * creation is sequential so failures identify the exact directory.
     */
    fun prepareRemoteFolders(
        targets: List<String>,
        onDone: (Boolean, String?) -> Unit,
    ): Boolean {
        if (viewOnly) {
            onDone(false, "仅观看模式下不能修改远端文件")
            return false
        }
        if (hasActiveTransfer()) {
            onDone(false, "请先等待当前传输结束")
            return false
        }
        if (targets.isEmpty()) {
            onDone(true, null)
            return true
        }
        fileState = fileState.copy(
            error = null,
            notice = "正在创建远端文件夹（${targets.size} 个）",
        )
        fun step(index: Int) {
            if (index >= targets.size) {
                onDone(true, null)
                return
            }
            val target = targets[index]
            val started = fileTransfer.createFolder(target) { ok, message ->
                scope.launch {
                    if (ok) {
                        step(index + 1)
                    } else {
                        onDone(false, message ?: "无法创建 $target")
                    }
                }
            }
            if (!started) {
                onDone(false, fileState.error ?: "无法创建远端文件夹")
            }
        }
        step(0)
        return true
    }

    /**
     * Downloads a remote folder. [openOutput] receives the manifest index (1-based) and the
     * relative file info and must return a writable local file.
     */
    fun downloadFolder(
        folderPath: String,
        folderName: String,
        openOutput: (Int, FileInfo) -> OutputStream?,
    ): Boolean {
        if (viewOnly) return false
        if (hasActiveTransfer() || uploadBatch != null || downloadBatch != null) {
            fileState = fileState.copy(error = "请先等待当前传输结束")
            return false
        }
        return fileTransfer.downloadFolder(folderPath, folderName, openOutput)
    }

    fun cancelFileTransfer() {
        fileTransfer.cancel()
        clearTransferBatch()
    }

    /** Drops a completed/failed transfer from the queue view. */
    fun clearFileTransferRecord() {
        if (hasActiveTransfer()) return
        clearTransferBatch()
        fileTransfer.clearRecord()
    }

    private fun onFileTransferState(next: FileTransferState) {
        fileState = next
        val transfer = next.transfer ?: return
        if (uploadBatch == null && downloadBatch == null) return
        when (transfer.status) {
            TransferStatus.COMPLETED -> {
                if (uploadBatch != null) startNextUpload() else startNextDownload()
            }

            TransferStatus.FAILED, TransferStatus.CANCELED -> {
                clearTransferBatch()
            }

            else -> Unit
        }
    }

    private fun startNextUpload() {
        val batch = uploadBatch ?: return
        val source = batch.getOrNull(batchCursor)
        if (source == null) {
            val count = batch.size
            clearTransferBatch()
            fileState = fileState.copy(notice = "批量上传完成（$count 个文件）")
            return
        }
        val input = runCatching { source.open() }.getOrNull()
        if (input == null) {
            clearTransferBatch()
            fileState = fileState.copy(error = "无法打开 ${source.name}")
            return
        }
        batchCursor += 1
        val started = fileTransfer.upload(
            name = source.name,
            size = source.size,
            modifiedTime = source.modifiedTime,
            input = input,
            remoteDir = source.remoteDir.ifBlank { uploadBatchDir ?: fileState.path },
            batchIndex = batchCursor,
            batchTotal = batch.size,
        )
        if (!started) {
            runCatching { input.close() }
            clearTransferBatch()
        }
    }

    private fun startNextDownload() {
        val batch = downloadBatch ?: return
        val source = batch.getOrNull(batchCursor)
        if (source == null) {
            val count = batch.size
            clearTransferBatch()
            fileState = fileState.copy(notice = "批量下载完成（$count 个文件）")
            return
        }
        val target = runCatching { source.openOutput() }.getOrNull()
        if (target == null) {
            clearTransferBatch()
            fileState = fileState.copy(error = "无法创建 ${source.name}")
            return
        }
        batchCursor += 1
        val started = fileTransfer.download(
            remotePath = source.remotePath,
            name = source.name,
            sizeHint = source.size,
            output = target.stream,
            batchIndex = batchCursor,
            batchTotal = batch.size,
        )
        if (!started) {
            target.abort()
            clearTransferBatch()
        }
    }

    private fun hasActiveTransfer(): Boolean =
        fileState.transfer?.status == TransferStatus.PREPARING ||
            fileState.transfer?.status == TransferStatus.TRANSFERRING ||
            fileState.transfer?.status == TransferStatus.WAITING

    private fun clearTransferBatch() {
        uploadBatch = null
        uploadBatchDir = null
        downloadBatch = null
        batchCursor = 0
    }

    fun handleGamepadKey(keyCode: Int, action: Int): Boolean {
        if (viewOnly) return false
        val emulation = gamepadEmulationMode != GamepadEmulationMode.OFF
        if (!emulation &&
            GamepadMapper.controlForKey(keyCode) == null &&
            keyCode != KeyEvent.KEYCODE_BUTTON_L2 &&
            keyCode != KeyEvent.KEYCODE_BUTTON_R2
        ) {
            return false
        }
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) return true
        if (emulation) {
            val down = action == KeyEvent.ACTION_DOWN
            when (keyCode) {
                KeyEvent.KEYCODE_BUTTON_L2 -> applyEmulated(
                    gamepadEmulation.onTriggerKey(left = true, down = down),
                )

                KeyEvent.KEYCODE_BUTTON_R2 -> applyEmulated(
                    gamepadEmulation.onTriggerKey(left = false, down = down),
                )

                else -> {
                    val control = GamepadMapper.controlForKey(keyCode) ?: return false
                    applyEmulated(gamepadEmulation.onButton(control, down))
                }
            }
            return true
        }
        gamepadState = GamepadMapper.applyKey(
            gamepadState,
            keyCode,
            action == KeyEvent.ACTION_DOWN,
        )
        return true
    }

    fun handleGamepadMotion(event: MotionEvent): Boolean {
        if (viewOnly) return false
        if (!event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) &&
            !event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)
        ) {
            return false
        }
        if (gamepadEmulationMode != GamepadEmulationMode.OFF) {
            val sample = GamepadMapper.applyMotion(GamepadState(), event, deadzone = 0f)
            applyEmulated(
                gamepadEmulation.onSticks(
                    leftX = sample.leftThumbX / 32767f,
                    leftY = -sample.leftThumbY / 32767f,
                    rightX = sample.rightThumbX / 32767f,
                    rightY = -sample.rightThumbY / 32767f,
                ),
            )
            applyEmulated(
                gamepadEmulation.onTriggers(
                    left = sample.leftTrigger / 255f,
                    right = sample.rightTrigger / 255f,
                ),
            )
            return true
        }
        gamepadState = GamepadMapper.applyMotion(
            gamepadState,
            event,
            deadzone = gamepadDeadzone,
            invertLeftY = invertLeftY,
            invertRightY = invertRightY,
        )
        return true
    }

    fun sendControlText(text: String): Boolean = rtc?.sendControlText(text) ?: false

    fun setAudioPlayout(enabled: Boolean) {
        rtc?.setAudioPlayout(enabled)
    }

    /**
     * Coalesces touchpad moves to ~60 Hz. The Duo's touchscreen reports up to 120 Hz;
     * forwarding every sample flooded the host and stalled its video capture for
     * seconds. Clicks pass force=true so the press happens at the exact cursor position.
     */
    fun mouseAbsolute(x: Float, y: Float, force: Boolean = false) {
        if (viewOnly) return
        val cx = x.coerceIn(0f, 1f)
        val cy = y.coerceIn(0f, 1f)
        if (force) {
            mouseMoveJob?.cancel()
            mouseMoveJob = null
            synchronized(mouseMoveLock) {
                mouseMoveX = cx
                mouseMoveY = cy
                mouseMoveDirty = false
            }
            sendAction("mouse_move_absolute", "abs_x" to cx, "abs_y" to cy)
            OpsTrace.count("mouse_send")
            return
        }
        synchronized(mouseMoveLock) {
            mouseMoveX = cx
            mouseMoveY = cy
            mouseMoveDirty = true
        }
        if (mouseMoveJob?.isActive == true) return
        mouseMoveJob = scope.launch(Dispatchers.Default) {
            while (true) {
                val px: Float
                val py: Float
                synchronized(mouseMoveLock) {
                    if (!mouseMoveDirty) return@launch
                    mouseMoveDirty = false
                    px = mouseMoveX
                    py = mouseMoveY
                }
                sendAction("mouse_move_absolute", "abs_x" to px, "abs_y" to py)
                OpsTrace.count("mouse_send")
                delay(16L)
            }
        }
    }

    fun mouseRelative(dx: Float, dy: Float) {
        if (viewOnly) return
        sendAction("mouse_move_relative", "delta_x" to dx, "delta_y" to dy)
    }

    fun mouseButton(button: Int, down: Boolean) {
        if (viewOnly) return
        if (down) {
            if (heldMouseButtons.add(button)) {
                sendAction("mouse_press", "button" to button)
            }
        } else {
            if (heldMouseButtons.remove(button)) {
                sendAction("mouse_release", "button" to button)
            }
        }
    }

    fun mouseClick(button: Int) {
        if (viewOnly) return
        sendAction("mouse_click", "button" to button)
    }

    /**
     * Native touch snapshot. The host expects a binary [Main.Message] with
     * `field 20 -> InputEvent -> TouchEvent` on CONTROL_DATA_CHANNEL, not JSON:
     * `Main { 1: seq, 2: nowMs, 20: { 1: { 1: type, 2: repeated {1:id,2:x,3:y,4:2,5:2} } } }`.
     * [type] is 1=START, 2=MOVE, 3=END, 4=CANCEL; x/y are normalized to the remote screen.
     */
    fun touchNative(type: Int, points: List<NativeTouchPoint>) {
        if (viewOnly) return
        if (type !in 1..4) return
        val valid = points
            .filter { it.id in 0..9 && it.x in 0f..1f && it.y in 0f..1f }
            .distinctBy { it.id }
            .take(10)
        if ((type <= 2) == valid.isEmpty()) return
        val touch = ProtoWriter().apply {
            integer(1, type.toLong())
            valid.forEach { point ->
                message(
                    2,
                    ProtoWriter().apply {
                        integer(1, point.id.toLong())
                        float(2, point.x)
                        float(3, point.y)
                        float(4, 2f)
                        float(5, 2f)
                    }.toByteArray(),
                )
            }
        }.toByteArray()
        val input = ProtoWriter().apply { message(1, touch) }.toByteArray()
        val payload = ProtoWriter().apply {
            integer(1, touchSeq.getAndIncrement())
            integer(2, System.currentTimeMillis())
            message(20, input)
        }.toByteArray()
        rtc?.sendControl(payload)
    }

    fun scroll(deltaX: Int, deltaY: Int) {
        if (viewOnly) return
        sendAction("mouse_scroll", "delta_x" to deltaX, "delta_y" to deltaY)
    }

    fun key(vk: Int, down: Boolean) {
        if (viewOnly) return
        if (down) {
            if (heldKeys.add(vk)) {
                sendAction("kbd_press", "key" to vk)
            }
        } else {
            if (heldKeys.remove(vk)) {
                sendAction("kbd_release", "key" to vk)
            }
        }
    }

    fun tapKey(vk: Int) {
        if (viewOnly) return
        key(vk, true)
        key(vk, false)
    }

    fun shortcut(keys: List<Int>) {
        if (viewOnly) return
        keys.forEach { key(it, true) }
        keys.asReversed().forEach { key(it, false) }
    }

    fun textInput(text: String) {
        if (viewOnly) return
        if (text.isEmpty()) return
        val sent = sendAction("text_input", "content" to text)
        if (!sent) {
            // CONTROL may not be open yet (or the host only supports the legacy path).
            // TEXT_DATA_CHANNEL carries Main.SendToRom{RomMsg_Text} with the official PPID 51.
            rtc?.sendProtobufText(UuRtcClient.TEXT_CHANNEL, SendToRom.encodeText(text))
        }
    }

    fun releaseAllKeys() {
        heldKeys.toList().forEach { key(it, false) }
    }

    fun releaseAllMouseButtons() {
        heldMouseButtons.toList().forEach { mouseButton(it, false) }
    }

    /** Releases keyboard, held mouse buttons, and neutralizes the pad in one call. */
    fun releaseAllInput() {
        mouseMoveJob?.cancel()
        mouseMoveJob = null
        synchronized(mouseMoveLock) { mouseMoveDirty = false }
        if (gamepadEmulationMode != GamepadEmulationMode.OFF) {
            applyEmulated(gamepadEmulation.releaseAll())
        }
        releaseAllKeys()
        releaseAllMouseButtons()
        releaseGamepad()
    }

    private fun applyEmulated(actions: List<EmulatedAction>) {
        for (action in actions) {
            when (action) {
                is EmulatedAction.Key -> key(action.vk, action.down)
                is EmulatedAction.MouseButton -> mouseButton(action.button, action.down)
                is EmulatedAction.MouseMove -> mouseRelative(action.dx, action.dy)
                is EmulatedAction.Scroll -> scroll(action.dx, action.dy)
            }
        }
    }

    /** Sends a neutral pad sample immediately; used when a page/menu takes over input. */
    fun releaseGamepad() {
        gamepadState = GamepadState()
        if (gamepadActive) {
            sendGamepadUpdate(GamepadState())
            gamepadSent = GamepadState()
            gamepadSentAt = SystemClock.elapsedRealtime()
        }
        cancelRumble()
    }

    private fun canGamepad(): Boolean =
        gamepadPassthrough &&
            gamepadEmulationMode == GamepadEmulationMode.OFF &&
            !gamepadSuppressed &&
            !viewOnly &&
            rtc != null

    private fun startGamepad() {
        if (gamepadActive || gamepadEmulationMode != GamepadEmulationMode.OFF || !canGamepad()) return
        gamepadActive = true
        gamepadState = GamepadState()
        gamepadSent = null
        gamepadSentAt = 0L
        sendAction("gpd_connect", "index" to 0)
        gamepadJob?.cancel()
        gamepadJob = scope.launch {
            while (isActive && gamepadActive) {
                val now = SystemClock.elapsedRealtime()
                val state = gamepadState
                if (state != gamepadSent || now - gamepadSentAt >= KEEPALIVE_MS) {
                    sendGamepadUpdate(state)
                    gamepadSent = state
                    gamepadSentAt = now
                }
                delay(FRAME_MS)
            }
        }
    }

    private fun stopGamepad() {
        val wasActive = gamepadActive
        gamepadActive = false
        gamepadJob?.cancel()
        gamepadJob = null
        if (wasActive) {
            sendGamepadUpdate(GamepadState())
            sendAction("gpd_disconnect", "index" to 0)
        }
        gamepadState = GamepadState()
        gamepadSent = null
        cancelRumble()
    }

    private fun sendGamepadUpdate(state: GamepadState) {
        sendAction(
            "gpd_update",
            "index" to 0,
            "buttons" to state.buttons,
            "left_trigger" to state.leftTrigger,
            "right_trigger" to state.rightTrigger,
            "left_thumb_x" to state.leftThumbX,
            "left_thumb_y" to state.leftThumbY,
            "right_thumb_x" to state.rightThumbX,
            "right_thumb_y" to state.rightThumbY,
        )
    }

    private fun handleHostControlMessage(text: String) {
        val json = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull() ?: return
        if (json.stringOrNull("action") != "gpd_vibration") return
        val left = json.get("left_motor")?.takeIf { !it.isJsonNull }?.let {
            runCatching { it.asInt }.getOrNull()
        } ?: 0
        val right = json.get("right_motor")?.takeIf { !it.isJsonNull }?.let {
            runCatching { it.asInt }.getOrNull()
        } ?: 0
        applyRumble(maxOf(left, right).coerceIn(0, 255))
    }

    private fun applyRumble(amplitude: Int) {
        if (!gamepadVibration) return
        val motor = vibrator ?: return
        if (amplitude <= 0) {
            cancelRumble()
            return
        }
        if (amplitude == rumbleAmplitude) return
        rumbleAmplitude = amplitude
        val effect = VibrationEffect.createWaveform(
            longArrayOf(0L, 1000L),
            intArrayOf(0, amplitude.coerceAtLeast(1)),
            0,
        )
        runCatching { motor.vibrate(effect) }
    }

    private fun cancelRumble() {
        if (rumbleAmplitude < 0) return
        rumbleAmplitude = -1
        runCatching { vibrator?.cancel() }
    }

    private fun maybeStartClipboard() {
        if (!clipboardSync || viewOnly || clipboardListening) return
        val manager = clipboardManager ?: return
        if (!dataChannels.containsKey(UuRtcClient.TEXT_CHANNEL)) return
        clipboardListening = true
        runCatching { manager.addPrimaryClipChangedListener(clipboardListener) }
    }

    private fun stopClipboard() {
        if (!clipboardListening) return
        clipboardListening = false
        runCatching { clipboardManager?.removePrimaryClipChangedListener(clipboardListener) }
    }

    private fun onLocalClipboardChanged() {
        if (!clipboardSync || viewOnly) return
        if (ignoreClipboardChange) {
            ignoreClipboardChange = false
            return
        }
        val text = runCatching {
            clipboardManager?.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(appContext)
                ?.toString()
        }.getOrNull() ?: return
        if (text.isEmpty() || text.length > ClipboardCodec.MAX_TEXT_LENGTH) return
        if (text == lastClipboardText) return
        lastClipboardText = text
        rtc?.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            ClipboardCodec.encodeTextRequest(clipboardRequestId++, text),
        )
    }

    private fun onRemoteClipboard(bytes: ByteArray) {
        if (!clipboardSync || viewOnly) return
        val incoming = runCatching { ClipboardCodec.parseIncomingText(bytes) }.getOrNull() ?: return
        val manager = clipboardManager ?: return
        if (incoming.text != lastClipboardText) {
            ignoreClipboardChange = true
            runCatching {
                manager.setPrimaryClip(ClipData.newPlainText("DuoRemote", incoming.text))
            }
            lastClipboardText = incoming.text
            scope.launch {
                delay(500)
                ignoreClipboardChange = false
            }
        }
        rtc?.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            ClipboardCodec.encodeTextResponse(incoming.id),
        )
    }

    private fun sendAction(action: String, vararg fields: Pair<String, Any>): Boolean {
        val payload = JsonObject().apply {
            addProperty("action", action)
            fields.forEach { (name, value) ->
                when (value) {
                    is Int -> addProperty(name, value)
                    is Long -> addProperty(name, value)
                    is Float -> addProperty(name, value)
                    is Double -> addProperty(name, value)
                    is Boolean -> addProperty(name, value)
                    is com.google.gson.JsonElement -> add(name, value)
                    else -> addProperty(name, value.toString())
                }
            }
        }
        return rtc?.sendControlText(payload.toString()) ?: false
    }

    private fun signalingListener(run: Int) = object : SignalingClient.Listener {
        override fun onSignalingReady() {
            if (run != generation) return
            setState(SessionStage.NEGOTIATING, "正在申请远控权限…")
        }

        override fun onRoomInfo(room: JsonObject) {
            if (run != generation) return
            val publisher = room.get("publisher")
            val clientId = when {
                publisher == null || publisher.isJsonNull -> null
                publisher.isJsonObject -> publisher.asJsonObject.stringOrNull("client_id")
                    ?: publisher.asJsonObject.stringOrNull("id")
                publisher.isJsonPrimitive -> runCatching { publisher.asString }.getOrNull()
                else -> null
            }
            if (clientId.isNullOrBlank()) {
                fail(IllegalStateException("房间内没有在线电脑"), retryable = false)
                return
            }
            remoteClientId = clientId
            val controlId = UUID.randomUUID().toString()
            appControlId = controlId
            signaling?.requestControl(
                lastOptions ?: ConnectOptions.encode(),
                controlId,
                lastStreamerData,
            )
        }

        override fun onControlGranted(grant: SignalingClient.ControlGrant) {
            if (run != generation) return
            val clientId = remoteClientId ?: grant.clientId
            remoteClientId = grant.clientId.ifBlank { clientId }
            iceId = grant.iceId
            val peer = UuRtcClient(appContext, eglContext(), rtcListener(run))
            rtc = peer
            setState(SessionStage.CONNECTING, "正在建立音视频通道…")
            peer.start(grant, roomIceServers)
            peer.setAudioPlayout(true)
            while (earlySoac.isNotEmpty()) {
                peer.handleSignal(earlySoac.removeFirst())
            }
        }

        override fun onSoac(payload: JsonObject) {
            if (run != generation) return
            val peer = rtc
            if (peer != null) {
                peer.handleSignal(payload)
            } else if (earlySoac.size < 128) {
                earlySoac.addLast(payload)
            }
        }

        override fun onReleased(reason: String) {
            if (run != generation) return
            fail(IllegalStateException(reason), retryable = false)
        }

        override fun onFailure(error: Throwable) {
            if (run != generation) return
            fail(error)
        }

        override fun onClosed() {
            if (run != generation || closing) return
            if (stage == SessionStage.CHANNEL_READY) {
                fail(IllegalStateException("信令连接已断开"))
            } else {
                fail(IllegalStateException("信令连接已关闭"))
            }
        }
    }

    private fun rtcListener(run: Int) = object : UuRtcClient.Listener {
        override fun onLocalOffer(sdp: String) {
            if (run != generation) return
            val clientId = remoteClientId ?: return
            val ice = iceId ?: return
            val control = appControlId ?: return
            signaling?.sendSoac(SoacCodec.description(clientId, "offer", sdp, ice, control))
        }

        override fun onLocalAnswer(sdp: String) {
            if (run != generation) return
            val clientId = remoteClientId ?: return
            val ice = iceId ?: return
            val control = appControlId ?: return
            signaling?.sendSoac(SoacCodec.description(clientId, "answer", sdp, ice, control))
        }

        override fun onLocalCandidate(candidate: IceCandidate) {
            if (run != generation) return
            val clientId = remoteClientId ?: return
            val ice = iceId ?: return
            val control = appControlId ?: return
            signaling?.sendSoac(
                SoacCodec.candidate(
                    clientId,
                    SoacCodec.candidateInit(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex),
                    ice,
                    control,
                ),
            )
        }

        override fun onRemoteVideoTrack(track: VideoTrack) {
            if (run != generation) return
            videoTrack = track
            if (stage != SessionStage.FAILED) {
                reconnectAttempts = 0
                reconnectJob?.cancel()
                reconnectJob = null
                setState(SessionStage.CHANNEL_READY, "串流通道已建立")
                startStats()
                startStallWatchdog()
                startGamepad()
            }
        }

        override fun onDataChannel(label: String, channel: DataChannel) {
            if (run != generation) return
            dataChannels[label] = channel
            if (label == UuRtcClient.CONTROL_CHANNEL && stage != SessionStage.FAILED) {
                reconnectAttempts = 0
                reconnectJob?.cancel()
                reconnectJob = null
                setState(SessionStage.CHANNEL_READY, "串流通道已建立")
                startStats()
                startGamepad()
            }
            if (label == UuRtcClient.CONTROL_CHANNEL || label == UuRtcClient.TEXT_CHANNEL) {
                maybeStartHandshake()
            }
            if (label == UuRtcClient.CONTROL_CHANNEL) {
                scheduleHostCursorSetting()
            }
            if (label == UuRtcClient.TEXT_CHANNEL) {
                maybeStartClipboard()
            }
        }

        override fun onConnectionState(state: PeerConnection.PeerConnectionState) {
            if (run != generation) return
            when (state) {
                PeerConnection.PeerConnectionState.CONNECTED -> {
                    disconnectJob?.cancel()
                    disconnectJob = null
                    setState(SessionStage.CHANNEL_READY, "串流通道已建立，视频渲染待接入")
                    startGamepad()
                    maybeStartHandshake()
                    scheduleHostCursorSetting(1500)
                }

                PeerConnection.PeerConnectionState.FAILED -> {
                    fail(IllegalStateException("无法建立 WebRTC 连接，请检查电脑在线与网络"))
                }

                PeerConnection.PeerConnectionState.DISCONNECTED -> {
                    if (stage == SessionStage.CHANNEL_READY) {
                        setState(SessionStage.CONNECTING, "网络已中断，正在等待恢复…")
                        stopGamepad()
                        releaseAllInput()
                        disconnectJob?.cancel()
                        disconnectJob = scope.launch {
                            delay(DISCONNECT_GRACE_MS)
                            if (stage == SessionStage.CONNECTING) {
                                fail(IllegalStateException("网络连接已断开，正在重试"))
                            }
                        }
                    }
                }

                else -> Unit
            }
        }

        override fun onIceConnectionState(state: PeerConnection.IceConnectionState) {
            if (run != generation) return
            if (state == PeerConnection.IceConnectionState.COMPLETED &&
                stage != SessionStage.FAILED
            ) {
                disconnectJob?.cancel()
                disconnectJob = null
                setState(SessionStage.CHANNEL_READY, "串流通道已建立")
                startGamepad()
            } else if (state == PeerConnection.IceConnectionState.CONNECTED &&
                stage == SessionStage.CONNECTING
            ) {
                setState(SessionStage.CONNECTING, "网络通道已就绪，正在协商加密…")
            }
        }

        override fun onFailure(error: Throwable) {
            if (run != generation) return
            fail(error)
        }

        override fun onControlMessage(text: String) {
            if (run != generation) return
            handleHostControlMessage(text)
        }

        override fun onTextMessage(bytes: ByteArray) {
            if (run != generation) return
            val probe = runCatching {
                MainFieldProbe.interestingFields(bytes)
            }.getOrNull().orEmpty()
            if (probe.isNotEmpty()) {
                OpsTrace.record("main_fields", probe.joinToString(","))
            }
            val screens = runCatching { ScreenSourcesCodec.parseMain(bytes) }.getOrNull()
            if (screens != null) {
                OpsTrace.record(
                    "screens",
                    "ids=${screens.ids.joinToString("/")};current=${screens.current}",
                )
            }
            val captureChange = runCatching { CaptureChangeCodec.parseMain(bytes) }.getOrNull()
            if (captureChange != null) {
                handleCaptureChange(captureChange)
                return
            }
            val reportError = runCatching { ReportErrorCodec.parseMain(bytes) }.getOrNull()
            if (reportError != null) {
                OpsTrace.record(
                    "report_error",
                    "action=${reportError.action};code=${reportError.errorCode};" +
                        "type=${reportError.typeValue};msg_len=${reportError.messageLength}",
                )
                return
            }
            val settingSync = runCatching { CaptureSettingSyncCodec.parseMain(bytes) }.getOrNull()
            if (settingSync != null) {
                OpsTrace.record(
                    "capture_setting",
                    "fps=${settingSync.fps};q=${settingSync.quality};" +
                        "res_type=${settingSync.resolutionType};" +
                        "size=${settingSync.width}x${settingSync.height}",
                )
                return
            }
            val secure = runCatching { SystemStateCodec.parseSecureDesktop(bytes) }.getOrNull()
            if (secure != null) {
                OpsTrace.record(
                    "secure_desktop",
                    "locked=${secure.locked};sas=${secure.sasShown};" +
                        "ui_ready=${secure.clientUiReady}",
                )
                return
            }
            val permission = runCatching { SystemStateCodec.parsePermission(bytes) }.getOrNull()
            if (permission != null) {
                OpsTrace.record(
                    "permission",
                    "video=${permission.videoCaptureAllowed};" +
                        "visible=${permission.contentVisible}",
                )
                return
            }
            if (handleCursorMessage(bytes)) return
            if (handleProtocolMessage(bytes)) return
            onRemoteClipboard(bytes)
        }
    }

    private fun resetCursorShape() {
        cursorShapeGeneration++
        cursorShapeJob?.cancel()
        cursorShapeJob = null
        cursorShapeHash = 0
        cursorShape = null
    }

    /**
     * CONTROL_DATA_CHANNEL carries `Main { 15: Cursor { 2: Image } }` shape updates.
     * Decode the PNG off the main thread and let the video overlay draw it at the
     * client's virtual cursor position. Returns true for every cursor message so it
     * does not fall through to the clipboard parser.
     */
    private fun handleCursorMessage(bytes: ByteArray): Boolean {
        val message = runCatching { CursorShapeCodec.parseMain(bytes) }.getOrNull() ?: return false
        if (message !is CursorMessage.Shape) return true
        val image = message.image
        val hash = image.png.contentHashCode()
        if (hash == cursorShapeHash) return true
        cursorShapeHash = hash
        val shapeGeneration = ++cursorShapeGeneration
        cursorShapeJob?.cancel()
        cursorShapeJob = scope.launch(Dispatchers.Default) {
            val decodeStarted = SystemClock.elapsedRealtime()
            val bitmap = runCatching {
                BitmapFactory.decodeByteArray(image.png, 0, image.png.size)
            }.getOrNull() ?: return@launch
            if (bitmap.width <= 0 || bitmap.height <= 0) return@launch
            OpsTrace.record(
                "cursor_png",
                "${SystemClock.elapsedRealtime() - decodeStarted}ms/${image.png.size}B",
            )
            val scaleX = bitmap.width.toFloat() / image.width.coerceAtLeast(1)
            val scaleY = bitmap.height.toFloat() / image.height.coerceAtLeast(1)
            val hotspotX = (image.hotspotX * scaleX).roundToInt().coerceIn(0, bitmap.width)
            val hotspotY = (image.hotspotY * scaleY).roundToInt().coerceIn(0, bitmap.height)
            withContext(Dispatchers.Main.immediate) {
                if (shapeGeneration == cursorShapeGeneration) {
                    cursorShape = RemoteCursorShape(bitmap, hotspotX, hotspotY)
                }
            }
        }
        return true
    }

    private fun handleProtocolMessage(bytes: ByteArray): Boolean {
        val controlResponse = runCatching { RemoteSettingsCodec.parseResponse(bytes) }.getOrNull()
        if (controlResponse != null &&
            pendingControlRpcs.remove(controlResponse.requestId) &&
            controlResponse.bodyFields.none { it == 4 }
        ) {
            OpsTrace.record(
                "control_rpc_ack",
                "id=${controlResponse.requestId};body=${controlResponse.bodyFields.joinToString("/")}",
            )
            return true
        }
        val incoming = runCatching { FileTransferCodec.parseMain(bytes) }.getOrNull() ?: return false
        return when (incoming) {
            is FileTransferCodec.Incoming.Action -> {
                if (incoming.action !in 0..1) {
                    OpsTrace.record("simple_action", "action=${incoming.action}")
                }
                if (incoming.action == 0) {
                    val sent = rtc?.sendBinary(
                        UuRtcClient.CONTROL_CHANNEL,
                        FileTransferCodec.encodeAction(
                            seq = incoming.seq,
                            timestamp = incoming.timestamp,
                            action = 1,
                            flags = FeatureFlags(),
                        ),
                    ) == true
                    if (sent) {
                        onProtocolReady()
                    }
                } else if (incoming.action == 1) {
                    onProtocolReady()
                }
                true
            }

            is FileTransferCodec.Incoming.Request,
            is FileTransferCodec.Incoming.Response,
            -> {
                fileTransfer.onMessage(bytes)
                true
            }

            FileTransferCodec.Incoming.Other -> false
        }
    }

    private fun onProtocolReady() {
        val firstReady = !protocolReady
        protocolReady = true
        handshakeJob?.cancel()
        handshakeJob = null
        // ConnectOptions asks for desktop capture, but the host keeps a per-window capture
        // source between sessions. The official client explicitly sends CaptureDesktop after
        // the control session is up; do the same so a stale window source cannot stall us.
        if (firstReady) {
            sendCaptureAction(4, "desktop_on_ready")
            // CursorSetting does not depend on the SimpleAction handshake; the control channel
            // is already open here, so only schedule it if the channel-open path did not.
            scheduleHostCursorSetting()
        }
    }

    /**
     * Send CursorSetting once the CONTROL channel has settled. The host may composite the
     * pointer from ConnectOptions alone, so touchpad mode must explicitly turn it off even if
     * the SimpleAction handshake never completes.
     */
    private fun scheduleHostCursorSetting(delayMs: Long = 600) {
        cursorSettingJob?.cancel()
        val run = generation
        cursorSettingJob = scope.launch {
            delay(delayMs)
            if (run != generation) return@launch
            if (rtc == null) return@launch
            sendHostCursorCapture(hostCursorCaptureRequested, "control_ready")
        }
    }

    private fun sendHostCursorCapture(enabled: Boolean, reason: String) {
        if (hostCursorCaptureApplied == enabled) return
        val requestId = controlRequestId++
        pendingControlRpcs.add(requestId)
        val sent = rtc?.sendBinary(
            UuRtcClient.CONTROL_CHANNEL,
            RemoteSettingsCodec.encodeCursorSetting(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                requestId = requestId,
                capture = enabled,
            ),
        ) == true
        if (sent) {
            hostCursorCaptureApplied = enabled
        } else {
            pendingControlRpcs.remove(requestId)
        }
        OpsTrace.record(
            "cursor_rpc",
            "id=$requestId;capture=$enabled;sent=$sent;$reason",
        )
    }

    /**
     * Called by the renderer for every decoded frame. A stall watchdog uses this only to know
     * whether the host is still producing pictures; it does not touch the video pipeline.
     */
    fun onVideoFrame() {
        lastVideoFrameAt = SystemClock.elapsedRealtime()
    }

    private fun sendCaptureAction(action: Int, reason: String) {
        val sent = rtc?.sendBinary(
            UuRtcClient.CONTROL_CHANNEL,
            FileTransferCodec.encodeAction(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                action = action,
            ),
        ) == true
        OpsTrace.record("capture_action", "action=$action;$reason;sent=$sent")
    }

    private fun handleCaptureChange(change: CaptureChange) {
        if (change.type == lastCaptureType) return
        lastCaptureType = change.type
        OpsTrace.record(
            "capture_change",
            "type=${change.type};value=${change.typeValue};desc_len=${change.description.length}",
        )
        if (rtc == null) return
        if (change.type == CaptureChange.TYPE_WINDOW || change.type == CaptureChange.TYPE_NONE) {
            sendCaptureAction(4, "desktop_after_change")
        }
    }

    /**
     * The host's capture pipeline occasionally stops producing frames while continuing to send
     * padding. Ask it to restart capture once the picture has been stale for 1.8 s, which is
     * shorter than the receiver's ~3 s keyframe wait.
     */
    private fun startStallWatchdog() {
        if (stallJob?.isActive == true) return
        stallJob = scope.launch {
            while (isActive) {
                delay(250L)
                if (videoTrack == null || rtc == null) continue
                val now = SystemClock.elapsedRealtime()
                val last = lastVideoFrameAt
                if (last == 0L || now - last < CAPTURE_STALL_MS) continue
                if (now - lastCaptureRestartAt < CAPTURE_RESTART_COOLDOWN_MS) continue
                lastCaptureRestartAt = now
                sendCaptureAction(8, "restart_after_stall=${now - last}ms")
            }
        }
    }

    private fun maybeStartHandshake() {
        if (protocolReady || handshakeJob?.isActive == true) return
        if (rtc == null) return
        handshakeJob = scope.launch {
            repeat(HANDSHAKE_ATTEMPTS) {
                if (protocolReady) return@launch
                val sent = rtc?.sendBinary(
                    UuRtcClient.CONTROL_CHANNEL,
                    FileTransferCodec.encodeAction(
                        seq = protocolSequence++,
                        timestamp = System.currentTimeMillis(),
                        action = 0,
                        // The reference clients attach the same FeatureFlag to the EchoRequest;
                        // without it this host never answers, so protocolReady stays false and
                        // every capture action is skipped.
                        flags = FeatureFlags(),
                    ),
                ) == true
                if (!sent) {
                    // onDataChannel fires before the channel is OPEN; keep retrying instead
                    // of giving up, otherwise protocolReady never flips and capture actions
                    // stay disabled for the whole session.
                    delay(300)
                    return@repeat
                }
                delay(500)
            }
        }
    }

    private fun startStats() {
        if (statsJob?.isActive == true) return
        statsStartedAt = SystemClock.elapsedRealtime()
        firstFrameMs = -1L
        synchronized(statsLock) {
            lastBytes = 0L
            lastFrames = 0L
            lastStatsAt = 0L
        }
        statsJob = scope.launch {
            while (isActive) {
                rtc?.collectStats { snapshot ->
                    val now = SystemClock.elapsedRealtime()
                    val bitrate: Double
                    val fps: Double
                    synchronized(statsLock) {
                        val elapsed = if (lastStatsAt == 0L) 0L else (now - lastStatsAt).coerceAtLeast(1L)
                        bitrate = if (lastStatsAt == 0L) 0.0 else {
                            (snapshot.bytesReceived - lastBytes).coerceAtLeast(0L) *
                                8.0 / elapsed / 1000.0
                        }
                        fps = if (lastStatsAt == 0L) 0.0 else {
                            (snapshot.framesDecoded - lastFrames).coerceAtLeast(0L) *
                                1000.0 / elapsed
                        }
                        lastBytes = snapshot.bytesReceived
                        lastFrames = snapshot.framesDecoded
                        lastStatsAt = now
                    }
                    if (firstFrameMs < 0L && snapshot.framesDecoded > 0L) {
                        firstFrameMs = (now - statsStartedAt).coerceAtLeast(0L)
                    }
                    val elapsedSeconds = (now - statsStartedAt).coerceAtLeast(0L) / 1000L
                    OpsTrace.sample(
                        fps = fps,
                        droppedFrames = snapshot.framesDropped,
                        freezeCount = snapshot.freezeCount,
                        freezeMs = snapshot.freezeMs,
                        bitrateMbps = bitrate,
                        jitterMs = snapshot.jitterMs,
                        jitterBufferMs = snapshot.jitterBufferMs,
                        width = snapshot.width,
                        height = snapshot.height,
                        keyFrames = snapshot.keyFramesDecoded,
                        packetsLost = snapshot.packetsLost,
                        packetsReceived = snapshot.packetsReceived,
                        framesReceived = snapshot.framesReceived,
                        ssrc = snapshot.ssrc,
                        nackCount = snapshot.nackCount,
                        pliCount = snapshot.pliCount,
                        firCount = snapshot.firCount,
                        pauseCount = snapshot.pauseCount,
                        assembled = snapshot.framesAssembled,
                        decodeMs = snapshot.totalDecodeMs,
                        processingMs = snapshot.totalProcessingMs,
                        assemblyMs = snapshot.totalAssemblyMs,
                        rttMs = snapshot.rttMs,
                    )
                    scope.launch(Dispatchers.Main.immediate) {
                        stats = StreamStats(
                            fps = fps,
                            width = snapshot.width,
                            height = snapshot.height,
                            bitrateMbps = bitrate,
                            rttMs = snapshot.rttMs,
                            decodeMs = if (snapshot.framesDecoded > 0L) {
                                snapshot.totalDecodeMs / snapshot.framesDecoded.toDouble()
                            } else {
                                0.0
                            },
                            jitterMs = snapshot.jitterMs,
                            jitterBufferMs = snapshot.jitterBufferMs,
                            freezeCount = snapshot.freezeCount,
                            freezeMs = snapshot.freezeMs,
                            packetsLost = snapshot.packetsLost,
                            packetsReceived = snapshot.packetsReceived,
                            droppedFrames = snapshot.framesDropped,
                            firstFrameMs = firstFrameMs,
                            codec = snapshot.codec,
                            elapsedSeconds = elapsedSeconds,
                        )
                    }
                }
                delay(1000)
            }
        }
    }

    private fun stopStats() {
        statsJob?.cancel()
        statsJob = null
        stats = StreamStats()
        stallJob?.cancel()
        stallJob = null
        lastVideoFrameAt = 0L
        lastCaptureRestartAt = 0L
        lastCaptureType = Int.MIN_VALUE
    }

    private fun setState(next: SessionStage, text: String?) {
        scope.launch(Dispatchers.Main.immediate) {
            stage = next
            message = text
        }
    }

    private fun fail(error: Throwable, retryable: Boolean = true) {
        if (stage == SessionStage.FAILED) return
        // Invalidate callbacks from the failed peer before scheduling a retry, otherwise a second
        // FAILED callback during the backoff window consumes another reconnect attempt.
        generation++
        releaseAllInput()
        stopGamepad()
        stopClipboard()
        disconnectJob?.cancel()
        disconnectJob = null
        closing = true
        stopStats()
        protocolReady = false
        protocolSequence = 1L
        controlRequestId = 1000L
        pendingControlRpcs.clear()
        hostCursorCaptureApplied = null
        cursorSettingJob?.cancel()
        cursorSettingJob = null
        handshakeJob?.cancel()
        handshakeJob = null
        clearTransferBatch()
        fileTransfer.reset()
        signaling?.close()
        signaling = null
        rtc?.close()
        rtc = null
        videoTrack = null
        dataChannels.clear()

        val deviceId = lastDeviceId
        if (retryable && autoReconnect && !userClosing && deviceId != null &&
            reconnectAttempts < MAX_RECONNECT
        ) {
            reconnectAttempts++
            val waitMs = 1000L shl reconnectAttempts
            setState(
                SessionStage.CONNECTING,
                "连接中断，${waitMs / 1000} 秒后重试（$reconnectAttempts/$MAX_RECONNECT）…",
            )
            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                delay(waitMs)
                if (!userClosing && lastDeviceId == deviceId) startConnect()
            }
        } else {
            setState(SessionStage.FAILED, ErrorText.friendly(error, "连接失败"))
        }
    }

    private fun JsonObject.stringOrNull(name: String): String? {
        val value = get(name) ?: return null
        if (value.isJsonNull) return null
        return runCatching { value.asString }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val FRAME_MS = 16L
        const val KEEPALIVE_MS = 500L
        const val DISCONNECT_GRACE_MS = 5000L
        const val MAX_RECONNECT = 3
        const val HANDSHAKE_ATTEMPTS = 12
        const val CAPTURE_STALL_MS = 1800L
        const val CAPTURE_RESTART_COOLDOWN_MS = 6000L
    }
}
