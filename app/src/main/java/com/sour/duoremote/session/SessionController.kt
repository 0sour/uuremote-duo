package com.sour.duoremote.session

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.core.content.FileProvider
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
import com.sour.duoremote.protocol.proto.ClipboardFileEntry
import com.sour.duoremote.protocol.proto.ClipboardImageCodec
import com.sour.duoremote.protocol.proto.ClipboardIncoming
import com.sour.duoremote.protocol.proto.CursorMessage
import com.sour.duoremote.protocol.proto.CursorShapeCodec
import com.sour.duoremote.protocol.proto.FeatureFlags
import com.sour.duoremote.protocol.proto.MainFieldProbe
import com.sour.duoremote.protocol.proto.PrivacyScreenCodec
import com.sour.duoremote.protocol.proto.ProtoWriter
import com.sour.duoremote.protocol.proto.RemoteSettingsCodec
import com.sour.duoremote.protocol.proto.ReportErrorCodec
import com.sour.duoremote.protocol.proto.RemoteScreen
import com.sour.duoremote.protocol.proto.ScreenSourcesCodec
import com.sour.duoremote.protocol.proto.HostGeneralMetrics
import com.sour.duoremote.protocol.proto.SuperScreenCodec
import com.sour.duoremote.protocol.proto.SendToRom
import com.sour.duoremote.protocol.proto.SystemMetricsCodec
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
import com.sour.duoremote.ui.files.LocalEntry
import com.sour.duoremote.ui.files.LocalFileAccess
import com.sour.duoremote.ui.files.LocalFolderWriter
import com.sour.duoremote.ui.files.LocalLocation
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
import java.io.File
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

    /** Sequential multi-task queue shown by the new file-transfer flow. */
    var transferTasks by mutableStateOf<List<TransferTask>>(emptyList())
        private set

    /** Recent finished/failed/canceled tasks, persisted across app restarts. */
    var transferHistory by mutableStateOf<List<TransferHistoryItem>>(emptyList())
        private set

    /** Latest Main 7 screen list from the host (physical / virtual / super). */
    var remoteScreens by mutableStateOf<List<RemoteScreen>>(emptyList())
        private set
    var currentRemoteScreenId by mutableStateOf(-1)
        private set
    var superScreenPending by mutableStateOf(false)
        private set
    var superScreenError by mutableStateOf<String?>(null)
        private set
    /** Set from the RPC acknowledgement so live options work even if Main 7 lags behind. */
    private var superRpcActive by mutableStateOf(false)
    var screenSwitching by mutableStateOf(false)
        private set
    var screenSwitchError by mutableStateOf<String?>(null)
        private set
    var virtualDisplayPending by mutableStateOf(false)
        private set
    var virtualDisplayError by mutableStateOf<String?>(null)
        private set

    /** Host privacy-screen mode: 1 off, 2 normal privacy, 3 enhanced / screen off. */
    var privacyMode by mutableStateOf(PrivacyScreenCodec.MODE_OFF)
        private set
    var privacyKnown by mutableStateOf(false)
        private set
    var privacyPending by mutableStateOf(false)
        private set
    var privacyNotice by mutableStateOf<String?>(null)
        private set

    /** Local countdown for scheduled shutdown; requires the session to stay connected. */
    var shutdownScheduledMinutes by mutableStateOf(0)
        private set
    var shutdownDeadlineAt by mutableStateOf(0L)
        private set

    /** General host capabilities reported by Main 13 SystemMetrics. */
    var hostGeneral by mutableStateOf<HostGeneralMetrics?>(null)
        private set

    val superScreenActive: Boolean
        get() = superRpcActive ||
            remoteScreens.firstOrNull { it.id == currentRemoteScreenId }?.isSuper == true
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
    private val pendingSuperScreenRpcs = ConcurrentHashMap<Long, Boolean>()
    private var superScreenRequestedEnter: Boolean? = null
    private var superScreenTimeoutJob: Job? = null
    private var superDesiredResolution = "follow"
    private var superDesiredFps = 60
    private var superDesiredScale = 100
    private var superDesiredQuality = "hd"
    private var superDesiredBitrate = 0
    private var pendingScreenSwitchId: Int? = null
    private var screenSwitchTimeoutJob: Job? = null
    private val pendingVirtualRpcs = ConcurrentHashMap<Long, Boolean>()
    private val pendingPrivacyRpcs = ConcurrentHashMap<Long, Int>()
    private val pendingVideoTrackRpcs = ConcurrentHashMap.newKeySet<Long>()
    private var lastRequestedVideoTrackKey: String? = null
    private var privacyRequestedMode: Int? = null
    private var privacyTimeoutJob: Job? = null
    private var shutdownTimerJob: Job? = null
    private var lockOnDisconnect = false
    private var desiredCodec = "h264"
    private var desiredTrueColor = false
    private var desiredHdr = false
    private var virtualOpCreate = false
    private var virtualOpAccepted = false
    private var virtualOpBeforeIds: Set<Int> = emptySet()
    private var virtualOpTargetId: Int? = null
    private var virtualOpTimeoutJob: Job? = null
    private var screenDesiredQuality = "hd"
    private var screenDesiredBitrate = 0
    private var screenDesiredFps = 60
    private var previousScreenWasSuper = false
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
    private val transferHistoryStore = TransferHistoryStore(appContext)
    private var nextTransferId = 1L
    private var activeTaskId: Long? = null
    private var activeTaskEngineId: Int? = null
    private var activeTaskActualName: String? = null
    private var activeTaskOpenUri: String? = null
    private var activeTaskMime: String? = null
    private var activeTaskAbort: (() -> Unit)? = null
    private var activeTaskFolderWriter: LocalFolderWriter? = null
    private var activeTaskJob: Job? = null
    private var activeTaskSpeedAt = 0L
    private var activeTaskSpeedDone = 0L
    private val fileTransfer = FileTransferEngine(
        send = { bytes -> rtc?.sendProtobufText(UuRtcClient.TEXT_CHANNEL, bytes) == true },
        onState = { next ->
            scope.launch(Dispatchers.Main.immediate) { onFileTransferState(next) }
        },
        now = { System.currentTimeMillis() },
    )

    init {
        transferHistory = transferHistoryStore.load()
        nextTransferId = (transferHistory.maxOfOrNull { it.id } ?: 0L) + 1L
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
    private var audioPlayback = true
    private var clipboardListening = false
    private var ignoreClipboardChange = false
    private var lastClipboardText: String? = null
    private var clipboardRequestId = 1L
    private var clipboardImageSeq = 1L
    private var clipboardImageRequestId = 70_000L
    private var pendingClipboardPayload: PendingClipboardPayload? = null
    private var offeredClipboardBytes: ByteArray? = null
    private var offeredClipboardFormat = 0
    private var offeredClipboardKey: String? = null
    private var offeredClipboardBlockCount = 0
    private var offeredClipboardNextBlock = 0
    private var clipboardFileReceiver: ClipboardFileReceiverState? = null
    private var clipboardFileSender: ClipboardFileSenderState? = null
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
        resetSuperScreenState()
        resetPrivacyState()
        resetHostActions()
        pendingVideoTrackRpcs.clear()
        lastRequestedVideoTrackKey = null
        hostGeneral = null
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
        resetSuperScreenState()
        resetPrivacyState()
        resetHostActions()
        pendingVideoTrackRpcs.clear()
        lastRequestedVideoTrackKey = null
        hostGeneral = null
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
        runOnMain { abortTransferQueue("连接已断开", TransferHistoryStatus.CANCELED) }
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
        audioPlayback: Boolean = true,
        lockOnDisconnect: Boolean = false,
        codec: String = "h264",
        trueColor: Boolean = false,
        hdr: Boolean = false,
    ) {
        this.audioPlayback = audioPlayback
        this.desiredCodec = if (codec == "h265") "h265" else "h264"
        this.desiredTrueColor = trueColor
        this.desiredHdr = hdr
        rtc?.setAudioPlayout(audioPlayback)
        val lockChanged = this.lockOnDisconnect != lockOnDisconnect
        this.lockOnDisconnect = lockOnDisconnect
        if (lockChanged && protocolReady) {
            sendAutoLockSetting(lockOnDisconnect, "settings_changed")
        }
        val emulationMode = GamepadEmulationMode.fromStorage(gamepadEmulation)
        val emulationChanged = this.gamepadEmulationMode != emulationMode
        val passthroughChanged = this.gamepadPassthrough != gamepadPassthrough
        val clipboardChanged = this.clipboardSync != clipboardSync
        val viewOnlyChanged = this.viewOnly != viewOnly
        if (viewOnly && !this.viewOnly) {
            // Enabling view-only must not leave a held key/button/pad sample on the host.
            releaseAllInput()
            runOnMain { abortTransferQueue("仅观看模式已开启", TransferHistoryStatus.CANCELED) }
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

    /** Adds one or more tasks and starts the first waiting task when the runner is idle. */
    fun enqueueTransfers(requests: List<TransferTask>): Int {
        if (viewOnly || requests.isEmpty()) return 0
        val added = requests.map { request ->
            request.copy(
                id = nextTransferId++,
                progress = 0f,
                done = 0L,
                speedBytesPerSec = 0L,
                status = QueueTaskStatus.WAITING,
                message = null,
            )
        }
        transferTasks = transferTasks + added
        startNextTransferTask()
        return added.size
    }

    fun pauseTransferTask(id: Long) {
        val task = transferTasks.firstOrNull { it.id == id } ?: return
        if (task.status == QueueTaskStatus.PAUSED) return
        if (activeTaskId == id) {
            if (fileTransfer.setPaused(true)) {
                updateTask(id) { it.copy(status = QueueTaskStatus.PAUSED, message = "已暂停") }
            }
        } else if (task.status == QueueTaskStatus.WAITING) {
            updateTask(id) { it.copy(status = QueueTaskStatus.PAUSED, message = "已暂停") }
        }
    }

    fun resumeTransferTask(id: Long) {
        val task = transferTasks.firstOrNull { it.id == id } ?: return
        if (task.status != QueueTaskStatus.PAUSED) return
        if (activeTaskId == id) {
            if (fileTransfer.setPaused(false)) {
                updateTask(id) { it.copy(status = QueueTaskStatus.ACTIVE, message = "传输中") }
            }
        } else {
            updateTask(id) { it.copy(status = QueueTaskStatus.WAITING, message = null) }
            startNextTransferTask()
        }
    }

    fun cancelTransferTask(id: Long) {
        val task = transferTasks.firstOrNull { it.id == id } ?: return
        val now = System.currentTimeMillis()
        if (activeTaskId == id) {
            activeTaskJob?.cancel()
            activeTaskJob = null
            val abort = activeTaskAbort
            activeTaskAbort = null
            abort?.invoke()
            val writer = activeTaskFolderWriter
            activeTaskFolderWriter = null
            writer?.deleteRoot()
            val actualName = activeTaskActualName ?: task.name
            activeTaskId = null
            activeTaskEngineId = null
            activeTaskActualName = null
            activeTaskOpenUri = null
            activeTaskMime = null
            clearTransferBatch()
            fileTransfer.cancel()
            if (!hasActiveTransfer()) fileTransfer.clearRecord()
            transferTasks = transferTasks.filterNot { it.id == id }
            addTransferHistory(
                TransferHistoryItem(
                    id = id,
                    direction = task.direction,
                    itemType = task.itemType,
                    name = actualName,
                    sourcePath = task.sourcePath,
                    destinationDir = task.destinationDir,
                    size = task.size.coerceAtLeast(0L),
                    status = TransferHistoryStatus.CANCELED,
                    message = "已取消",
                    timestamp = now,
                ),
            )
            startNextTransferTask()
        } else {
            transferTasks = transferTasks.filterNot { it.id == id }
            addTransferHistory(
                TransferHistoryItem(
                    id = id,
                    direction = task.direction,
                    itemType = task.itemType,
                    name = task.name,
                    sourcePath = task.sourcePath,
                    destinationDir = task.destinationDir,
                    size = task.size.coerceAtLeast(0L),
                    status = TransferHistoryStatus.CANCELED,
                    message = "已取消",
                    timestamp = now,
                ),
            )
        }
    }

    fun retryTransferHistory(id: Long) {
        val entry = transferHistory.firstOrNull { it.id == id } ?: return
        if (viewOnly) return
        transferHistory = transferHistory.filterNot { it.id == id }
        transferHistoryStore.save(transferHistory)
        val task = TransferTask(
            id = nextTransferId++,
            direction = entry.direction,
            itemType = entry.itemType,
            name = transferSourceName(entry.sourcePath, entry.name),
            sourcePath = entry.sourcePath,
            destinationDir = entry.destinationDir,
            size = entry.size.coerceAtLeast(0L),
        )
        transferTasks = transferTasks + task
        startNextTransferTask()
    }

    fun removeTransferHistory(id: Long) {
        transferHistory = transferHistory.filterNot { it.id == id }
        transferHistoryStore.save(transferHistory)
    }

    fun clearTransferHistory() {
        transferHistory = emptyList()
        transferHistoryStore.save(emptyList())
    }

    private fun addTransferHistory(item: TransferHistoryItem) {
        val next = (listOf(item) + transferHistory).take(TransferHistoryStore.MAX_HISTORY)
        transferHistory = next
        transferHistoryStore.save(next)
    }

    private fun updateTask(id: Long, transform: (TransferTask) -> TransferTask) {
        transferTasks = transferTasks.map { if (it.id == id) transform(it) else it }
    }

    private fun startNextTransferTask() {
        if (viewOnly || activeTaskId != null) return
        val index = transferTasks.indexOfFirst { it.status == QueueTaskStatus.WAITING }
        if (index < 0) return
        val task = transferTasks[index].copy(
            status = QueueTaskStatus.ACTIVE,
            progress = 0f,
            done = 0L,
            speedBytesPerSec = 0L,
            message = "准备中",
        )
        transferTasks = transferTasks.toMutableList().also { it[index] = task }
        activeTaskId = task.id
        activeTaskEngineId = null
        activeTaskActualName = null
        activeTaskOpenUri = null
        activeTaskMime = null
        activeTaskAbort = null
        activeTaskFolderWriter = null
        activeTaskJob = null
        activeTaskSpeedAt = System.currentTimeMillis()
        activeTaskSpeedDone = 0L
        // A completed/failed previous record may still be shown; it has no active engine state.
        if (!hasActiveTransfer()) fileTransfer.clearRecord()
        when (task.direction) {
            TransferDirection.DOWNLOAD -> startDownloadTask(task)
            TransferDirection.UPLOAD -> startUploadTask(task)
        }
    }

    private fun startDownloadTask(task: TransferTask) {
        val location = LocalLocation("", "", task.destinationDir)
        if (task.itemType == TransferItemType.FOLDER) {
            val writer = LocalFileAccess.createFolderWriter(appContext, location, task.name)
            if (writer == null) {
                failActiveTask("无法创建目标文件夹")
                return
            }
            activeTaskFolderWriter = writer
            activeTaskActualName = writer.folderName
            if (writer.folderName != task.name) {
                updateTask(task.id) { it.copy(name = writer.folderName) }
            }
            val started = fileTransfer.downloadFolder(
                folderPath = task.sourcePath,
                folderName = task.name,
            ) { _, info ->
                writer.open(info.relPath)?.stream
            }
            if (!started) {
                if (activeTaskId == task.id) {
                    writer.deleteRoot()
                    activeTaskFolderWriter = null
                    failActiveTask(fileState.error ?: "无法开始下载文件夹")
                }
            } else {
                activeTaskEngineId = fileTransfer.state.transfer?.id
            }
            return
        }
        val output = LocalFileAccess.createOutput(appContext, location, task.name)
        if (output == null) {
            failActiveTask("无法创建本地文件")
            return
        }
        activeTaskAbort = output.delete
        activeTaskActualName = output.name
        activeTaskOpenUri = output.openUri
        activeTaskMime = output.mime
        if (output.name != task.name) {
            updateTask(task.id) { it.copy(name = output.name) }
        }
        val started = fileTransfer.download(
            remotePath = task.sourcePath,
            name = task.name,
            sizeHint = task.size,
            output = output.stream,
        )
        if (!started) {
            if (activeTaskId == task.id) {
                output.delete()
                activeTaskAbort = null
                failActiveTask(fileState.error ?: "无法开始下载")
            }
        } else {
            activeTaskEngineId = fileTransfer.state.transfer?.id
        }
    }

    private fun startUploadTask(task: TransferTask) {
        if (task.itemType == TransferItemType.FOLDER) {
            activeTaskJob = scope.launch(Dispatchers.Main.immediate) {
                updateTask(task.id) { it.copy(message = "正在扫描文件夹…") }
                val tree = withContext(Dispatchers.IO) {
                    LocalFileAccess.collectTree(
                        LocalEntry(
                            name = task.name,
                            isDirectory = true,
                            size = -1L,
                            modifiedTime = 0L,
                            path = task.sourcePath,
                        ),
                    )
                }
                if (activeTaskId != task.id) return@launch
                if (tree == null) {
                    failActiveTask("无法读取文件夹，或文件数量超过 5000")
                    return@launch
                }
                if (tree.files.isEmpty() && tree.folders.isEmpty()) {
                    failActiveTask("文件夹为空")
                    return@launch
                }
                val total = tree.files.sumOf { it.size.coerceAtLeast(0L) }
                updateTask(task.id) {
                    it.copy(size = total, message = "正在创建远端文件夹…")
                }
                val remoteRoot = joinRemoteTransferPath(task.destinationDir, task.name)
                val folders = buildList {
                    add(remoteRoot)
                    tree.folders.forEach { add(joinRemoteTransferPath(remoteRoot, it)) }
                }
                val prepared = prepareRemoteFolders(folders) { ok, message ->
                    scope.launch(Dispatchers.Main.immediate) {
                        if (activeTaskId != task.id) return@launch
                        if (!ok) {
                            failActiveTask(message ?: "无法创建远端文件夹")
                            return@launch
                        }
                        if (tree.files.isEmpty()) {
                            completeActiveTask()
                            return@launch
                        }
                        val sources = tree.files.map { file ->
                            val parent = file.relativePath.substringBeforeLast('/', "")
                            UploadSource(
                                name = file.name,
                                size = file.size,
                                modifiedTime = file.modifiedTime,
                                open = file.open,
                                remoteDir = if (parent.isEmpty()) {
                                    remoteRoot
                                } else {
                                    joinRemoteTransferPath(remoteRoot, parent)
                                },
                            )
                        }
                        updateTask(task.id) { it.copy(message = "上传中") }
                        activeTaskEngineId = null
                        if (!uploadFiles(sources, remoteRoot)) {
                            if (activeTaskId == task.id) {
                                failActiveTask(fileState.error ?: "无法开始上传")
                            }
                        } else {
                            activeTaskEngineId = fileTransfer.state.transfer?.id
                        }
                    }
                }
                if (!prepared && activeTaskId == task.id) {
                    failActiveTask(fileState.error ?: "无法开始创建远端文件夹")
                }
            }
            return
        }
        val file = File(task.sourcePath)
        if (!file.isFile) {
            failActiveTask("找不到本地文件")
            return
        }
        val size = file.length()
        val input = runCatching { file.inputStream() }.getOrNull()
        if (input == null) {
            failActiveTask("无法打开 ${task.name}")
            return
        }
        updateTask(task.id) { it.copy(size = size) }
        activeTaskEngineId = null
        val started = fileTransfer.upload(
            name = task.name,
            size = size,
            modifiedTime = file.lastModified() / 1000L,
            input = input,
            remoteDir = task.destinationDir,
        )
        if (!started) {
            runCatching { input.close() }
            if (activeTaskId == task.id) {
                failActiveTask(fileState.error ?: "无法开始上传")
            }
        } else {
            activeTaskEngineId = fileTransfer.state.transfer?.id
        }
    }

    private fun completeActiveTask() {
        val id = activeTaskId ?: return
        val task = transferTasks.firstOrNull { it.id == id } ?: run {
            resetActiveTaskState()
            return
        }
        val name = activeTaskActualName ?: task.name
        val engineTotal = fileState.transfer?.total ?: 0L
        val total = maxOf(task.size, engineTotal, task.done)
        transferTasks = transferTasks.filterNot { it.id == id }
        addTransferHistory(
            TransferHistoryItem(
                id = id,
                direction = task.direction,
                itemType = task.itemType,
                name = name,
                sourcePath = task.sourcePath,
                destinationDir = task.destinationDir,
                size = total,
                status = TransferHistoryStatus.COMPLETED,
                message = null,
                timestamp = System.currentTimeMillis(),
                openUri = if (task.direction == TransferDirection.DOWNLOAD &&
                    task.itemType == TransferItemType.FILE
                ) {
                    activeTaskOpenUri
                } else {
                    null
                },
                mime = if (task.direction == TransferDirection.DOWNLOAD &&
                    task.itemType == TransferItemType.FILE
                ) {
                    activeTaskMime
                } else {
                    null
                },
            ),
        )
        // The completed output must stay on disk; only clear runner bookkeeping.
        activeTaskAbort = null
        activeTaskFolderWriter = null
        resetActiveTaskState()
        clearTransferBatch()
        if (!hasActiveTransfer()) fileTransfer.clearRecord()
        startNextTransferTask()
    }

    private fun failActiveTask(
        message: String,
        status: TransferHistoryStatus = TransferHistoryStatus.FAILED,
    ) {
        val id = activeTaskId ?: return
        val task = transferTasks.firstOrNull { it.id == id } ?: run {
            resetActiveTaskState()
            return
        }
        val name = activeTaskActualName ?: task.name
        val size = maxOf(task.size, fileState.transfer?.total ?: 0L, task.done)
        transferTasks = transferTasks.filterNot { it.id == id }
        addTransferHistory(
            TransferHistoryItem(
                id = id,
                direction = task.direction,
                itemType = task.itemType,
                name = name,
                sourcePath = task.sourcePath,
                destinationDir = task.destinationDir,
                size = size.coerceAtLeast(0L),
                status = status,
                message = message,
                timestamp = System.currentTimeMillis(),
            ),
        )
        resetActiveTaskState()
        clearTransferBatch()
        if (!hasActiveTransfer()) fileTransfer.clearRecord()
        startNextTransferTask()
    }

    private fun resetActiveTaskState() {
        activeTaskJob?.cancel()
        activeTaskJob = null
        activeTaskId = null
        activeTaskEngineId = null
        activeTaskActualName = null
        activeTaskOpenUri = null
        activeTaskMime = null
        activeTaskAbort = null
        activeTaskFolderWriter = null
        activeTaskSpeedAt = 0L
        activeTaskSpeedDone = 0L
    }

    private fun updateActiveTaskProgress(transfer: ActiveTransfer) {
        val id = activeTaskId ?: return
        val task = transferTasks.firstOrNull { it.id == id } ?: return
        val batchFolder = task.itemType == TransferItemType.FOLDER &&
            task.direction == TransferDirection.UPLOAD &&
            transfer.batchTotal > 1
        val raw = if (batchFolder) {
            ((transfer.batchIndex - 1).coerceAtLeast(0) + transfer.progress) /
                transfer.batchTotal.toFloat()
        } else {
            transfer.progress
        }
        val progress = raw.coerceIn(0f, 1f)
        val total = maxOf(task.size, transfer.total)
        val done = if (total > 0L) (total * progress).toLong() else transfer.done
        val now = System.currentTimeMillis()
        var speed = task.speedBytesPerSec
        if (now - activeTaskSpeedAt >= 450L) {
            val dt = (now - activeTaskSpeedAt) / 1000.0
            val delta = done - activeTaskSpeedDone
            if (dt > 0.0 && delta > 0L) speed = (delta / dt).toLong()
            activeTaskSpeedAt = now
            activeTaskSpeedDone = done
        }
        updateTask(id) {
            val paused = it.status == QueueTaskStatus.PAUSED
            it.copy(
                name = activeTaskActualName ?: it.name,
                size = if (total > 0L) total else it.size,
                progress = progress,
                done = done,
                speedBytesPerSec = if (paused) 0L else speed,
                message = if (paused) "已暂停" else transfer.message ?: when (transfer.status) {
                    TransferStatus.PREPARING -> "准备中"
                    TransferStatus.TRANSFERRING -> "传输中"
                    TransferStatus.WAITING -> "等待中"
                    else -> it.message
                },
            )
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            block()
        } else {
            scope.launch(Dispatchers.Main.immediate) { block() }
        }
    }

    /** Ends all queued/active work when the session drops or closes; history keeps the reason. */
    private fun abortTransferQueue(reason: String, activeStatus: TransferHistoryStatus) {
        activeTaskJob?.cancel()
        activeTaskJob = null
        val activeId = activeTaskId
        val activeName = activeTaskActualName
        activeTaskAbort?.invoke()
        activeTaskAbort = null
        activeTaskFolderWriter?.deleteRoot()
        activeTaskFolderWriter = null
        val now = System.currentTimeMillis()
        val additions = ArrayList<TransferHistoryItem>()
        for (task in transferTasks) {
            val isActive = task.id == activeId
            val status = if (isActive) activeStatus else TransferHistoryStatus.CANCELED
            val size = maxOf(task.size, task.done)
            additions += TransferHistoryItem(
                id = task.id,
                direction = task.direction,
                itemType = task.itemType,
                name = if (isActive) activeName ?: task.name else task.name,
                sourcePath = task.sourcePath,
                destinationDir = task.destinationDir,
                size = size.coerceAtLeast(0L),
                status = status,
                message = reason,
                timestamp = now,
            )
        }
        if (additions.isNotEmpty()) {
            val next = (additions + transferHistory).take(TransferHistoryStore.MAX_HISTORY)
            transferHistory = next
            transferHistoryStore.save(next)
        }
        transferTasks = emptyList()
        resetActiveTaskState()
        clearTransferBatch()
    }

    private fun onFileTransferState(next: FileTransferState) {
        fileState = next
        val transfer = next.transfer
        if (activeTaskId != null) {
            if (transfer == null) return
            // Ignore stale events from a previous engine transfer (for example the CANCELED
            // callback delivered after a task was removed and the next one started).
            if (activeTaskEngineId != null && transfer.id != activeTaskEngineId) return
            when (transfer.status) {
                TransferStatus.PREPARING,
                TransferStatus.TRANSFERRING,
                TransferStatus.WAITING,
                -> updateActiveTaskProgress(transfer)

                TransferStatus.COMPLETED -> {
                    if (uploadBatch != null || downloadBatch != null) {
                        if (uploadBatch != null) startNextUpload() else startNextDownload()
                    } else {
                        completeActiveTask()
                    }
                }

                TransferStatus.FAILED -> {
                    activeTaskAbort?.invoke()
                    activeTaskAbort = null
                    activeTaskFolderWriter?.deleteRoot()
                    activeTaskFolderWriter = null
                    clearTransferBatch()
                    failActiveTask(
                        transfer.message ?: next.error ?: "传输失败",
                        TransferHistoryStatus.FAILED,
                    )
                }

                TransferStatus.CANCELED -> {
                    activeTaskAbort?.invoke()
                    activeTaskAbort = null
                    activeTaskFolderWriter?.deleteRoot()
                    activeTaskFolderWriter = null
                    clearTransferBatch()
                    failActiveTask(
                        transfer.message ?: "已取消",
                        TransferHistoryStatus.CANCELED,
                    )
                }
            }
            return
        }
        // Legacy single/batch path used by old callers outside the new queue.
        if (transfer == null) return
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
            if (activeTaskId != null) {
                completeActiveTask()
            } else {
                fileState = fileState.copy(notice = "批量上传完成（$count 个文件）")
            }
            return
        }
        val input = runCatching { source.open() }.getOrNull()
        if (input == null) {
            clearTransferBatch()
            if (activeTaskId != null) {
                failActiveTask("无法打开 ${source.name}")
            } else {
                fileState = fileState.copy(error = "无法打开 ${source.name}")
            }
            return
        }
        val taskIdBefore = activeTaskId
        batchCursor += 1
        activeTaskEngineId = null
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
            if (taskIdBefore != null && activeTaskId == taskIdBefore) {
                failActiveTask(fileState.error ?: "无法开始上传")
            } else if (taskIdBefore == null) {
                fileState = fileState.copy(error = fileState.error ?: "无法开始上传")
            }
        } else {
            activeTaskEngineId = fileTransfer.state.transfer?.id
        }
    }

    private fun startNextDownload() {
        val batch = downloadBatch ?: return
        val source = batch.getOrNull(batchCursor)
        if (source == null) {
            val count = batch.size
            clearTransferBatch()
            if (activeTaskId != null) {
                completeActiveTask()
            } else {
                fileState = fileState.copy(notice = "批量下载完成（$count 个文件）")
            }
            return
        }
        val target = runCatching { source.openOutput() }.getOrNull()
        if (target == null) {
            clearTransferBatch()
            if (activeTaskId != null) {
                failActiveTask("无法创建 ${source.name}")
            } else {
                fileState = fileState.copy(error = "无法创建 ${source.name}")
            }
            return
        }
        val taskIdBefore = activeTaskId
        batchCursor += 1
        activeTaskEngineId = null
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
            if (taskIdBefore != null && activeTaskId == taskIdBefore) {
                failActiveTask(fileState.error ?: "无法开始下载")
            } else if (taskIdBefore == null) {
                fileState = fileState.copy(error = fileState.error ?: "无法开始下载")
            }
        } else {
            activeTaskEngineId = fileTransfer.state.transfer?.id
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
        audioPlayback = enabled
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
        resetClipboardImageState()
        if (!clipboardListening) return
        clipboardListening = false
        runCatching { clipboardManager?.removePrimaryClipChangedListener(clipboardListener) }
    }

    private fun resetClipboardImageState() {
        pendingClipboardPayload = null
        offeredClipboardBytes = null
        offeredClipboardFormat = 0
        offeredClipboardKey = null
        offeredClipboardBlockCount = 0
        offeredClipboardNextBlock = 0
        clipboardFileReceiver?.output?.let { out -> runCatching { out.close() } }
        clipboardFileReceiver?.staging?.let { dir -> dir.deleteRecursively() }
        clipboardFileReceiver = null
        clipboardFileSender = null
    }

    private fun onLocalClipboardChanged() {
        if (!clipboardSync || viewOnly) return
        if (ignoreClipboardChange) {
            ignoreClipboardChange = false
            return
        }
        val clip = clipboardManager?.primaryClip?.takeIf { it.itemCount > 0 }
        val uris = clip?.let { c ->
            (0 until c.itemCount).mapNotNull { c.getItemAt(it).uri }
        }.orEmpty()
        if (uris.isNotEmpty()) {
            val onlyFirstImage = uris.size == 1 && run {
                val mime = runCatching { appContext.contentResolver.getType(uris[0]) }.getOrNull()
                mime?.startsWith("image/") == true ||
                    clip?.description?.hasMimeType("image/*") == true
            }
            if (!onlyFirstImage && offerLocalClipboardFiles(uris)) return
        }
        val item = clip?.getItemAt(0)
        val uri = item?.uri
        if (uri != null) {
            val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
            val imageMime = mime?.startsWith("image/") == true ||
                clip.description?.hasMimeType("image/*") == true
            if (imageMime) {
                val image = readLocalClipboardImage(uri) ?: return
                val dib = ClipboardImageCodec.imageToDib(image) ?: return
                if (offeredClipboardFormat == ClipboardImageCodec.FORMAT_DIBV5 &&
                    offeredClipboardBytes?.contentEquals(dib) == true
                ) {
                    return
                }
                resetClipboardImageState()
                offeredClipboardBytes = dib
                offeredClipboardFormat = ClipboardImageCodec.FORMAT_DIBV5
                val sent = rtc?.sendProtobufText(
                    UuRtcClient.TEXT_CHANNEL,
                    ClipboardImageCodec.encodeFormatList(
                        seq = clipboardImageSeq++,
                        timestamp = System.currentTimeMillis(),
                        id = clipboardImageRequestId++,
                        formatIds = listOf(ClipboardImageCodec.FORMAT_DIBV5),
                    ),
                ) == true
                OpsTrace.record("clipboard_image_offer", "bytes=${dib.size};sent=$sent")
                return
            }
        }
        val text = runCatching {
            clip?.getItemAt(0)?.coerceToText(appContext)?.toString()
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
        if (handleClipboardFormatSync(bytes)) return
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

    private fun handleClipboardFormatSync(bytes: ByteArray): Boolean {
        val incoming = runCatching { ClipboardImageCodec.parseIncoming(bytes) }.getOrNull() ?: return false
        val currentRtc = rtc ?: return true
        fun send(payload: ByteArray) {
            currentRtc.sendProtobufText(UuRtcClient.TEXT_CHANNEL, payload)
        }
        when (incoming) {
            is ClipboardIncoming.FormatList -> {
                send(
                    ClipboardImageCodec.encodeFormatListResponse(
                        clipboardImageSeq++,
                        System.currentTimeMillis(),
                        incoming.id,
                    ),
                )
                val fileOffer = incoming.formatIds.any {
                    it == ClipboardImageCodec.FORMAT_FILE_GROUP_DESCRIPTOR ||
                        it == ClipboardImageCodec.FORMAT_FILE_CONTENTS
                } || incoming.formatNames.any {
                    it.equals("FileGroupDescriptorW", ignoreCase = true) ||
                        it.equals("FileContents", ignoreCase = true)
                }
                if (fileOffer) {
                    pendingClipboardPayload = null
                    abortClipboardFileReceiver(currentRtc, sendCancel = true)
                    startClipboardFileReceiver(currentRtc, incoming)
                } else {
                    abortClipboardFileReceiver(currentRtc, sendCancel = true)
                    if (pendingClipboardPayload == null) {
                        val format = when {
                            ClipboardImageCodec.FORMAT_UNICODE_TEXT in incoming.formatIds ->
                                ClipboardImageCodec.FORMAT_UNICODE_TEXT

                            ClipboardImageCodec.FORMAT_DIBV5 in incoming.formatIds ->
                                ClipboardImageCodec.FORMAT_DIBV5

                            ClipboardImageCodec.FORMAT_DIB in incoming.formatIds ->
                                ClipboardImageCodec.FORMAT_DIB

                            else -> null
                        }
                        if (format != null) {
                            val key = UUID.randomUUID().toString()
                            pendingClipboardPayload = PendingClipboardPayload(format, key)
                            send(
                                ClipboardImageCodec.encodeFormatAsk(
                                    seq = clipboardImageSeq++,
                                    timestamp = System.currentTimeMillis(),
                                    id = clipboardImageRequestId++,
                                    formatId = format,
                                    blockKey = key,
                                ),
                            )
                        }
                    }
                }
            }

            is ClipboardIncoming.FormatAsk -> {
                val offered = offeredClipboardBytes
                val validKey = incoming.blockKey.isNotEmpty() && incoming.blockKey.length <= 128
                val supported = offered != null && validKey &&
                    incoming.formatId == offeredClipboardFormat
                if (!supported) {
                    send(
                        ClipboardImageCodec.encodeFormatConfirm(
                            clipboardImageSeq++,
                            System.currentTimeMillis(),
                            incoming.id,
                            ClipboardImageCodec.CB_FAILED,
                            incoming.blockKey,
                            0,
                        ),
                    )
                } else {
                    val count = ((offered!!.size + ClipboardImageCodec.BLOCK_BYTES - 1) /
                        ClipboardImageCodec.BLOCK_BYTES).coerceAtLeast(1)
                    offeredClipboardKey = incoming.blockKey
                    offeredClipboardBlockCount = count
                    offeredClipboardNextBlock = 1
                    send(
                        ClipboardImageCodec.encodeFormatConfirm(
                            clipboardImageSeq++,
                            System.currentTimeMillis(),
                            incoming.id,
                            ClipboardImageCodec.CB_SUCCEEDED,
                            incoming.blockKey,
                            count,
                        ),
                    )
                    sendNextOfferedClipboardBlock(currentRtc)
                }
            }

            is ClipboardIncoming.DataBlock -> {
                val pending = pendingClipboardPayload
                if (pending == null || pending.blockKey != incoming.blockKey) {
                    send(
                        ClipboardImageCodec.encodeBlockConfirm(
                            clipboardImageSeq++,
                            System.currentTimeMillis(),
                            incoming.id,
                            incoming.blockKey,
                            incoming.blockId,
                            ClipboardImageCodec.CB_FAILED,
                        ),
                    )
                    return true
                }
                if (incoming.blockId !in 1..ClipboardImageCodec.MAX_BLOCKS) {
                    pendingClipboardPayload = null
                    send(
                        ClipboardImageCodec.encodeBlockConfirm(
                            clipboardImageSeq++,
                            System.currentTimeMillis(),
                            incoming.id,
                            incoming.blockKey,
                            incoming.blockId,
                            ClipboardImageCodec.CB_FAILED,
                        ),
                    )
                    return true
                }
                val limit = if (pending.format == ClipboardImageCodec.FORMAT_UNICODE_TEXT) {
                    ClipboardImageCodec.MAX_TEXT_BYTES
                } else {
                    ClipboardImageCodec.MAX_IMAGE_BYTES
                }
                val previous = pending.parts[incoming.blockId]
                if (previous != null && !previous.contentEquals(incoming.data)) {
                    pendingClipboardPayload = null
                    send(
                        ClipboardImageCodec.encodeBlockConfirm(
                            clipboardImageSeq++,
                            System.currentTimeMillis(),
                            incoming.id,
                            incoming.blockKey,
                            incoming.blockId,
                            ClipboardImageCodec.CB_FAILED,
                        ),
                    )
                    return true
                }
                if (previous == null) {
                    if (pending.bytes + incoming.data.size > limit) {
                        pendingClipboardPayload = null
                        send(
                            ClipboardImageCodec.encodeBlockConfirm(
                                clipboardImageSeq++,
                                System.currentTimeMillis(),
                                incoming.id,
                                incoming.blockKey,
                                incoming.blockId,
                                ClipboardImageCodec.CB_FAILED,
                            ),
                        )
                        return true
                    }
                    pending.parts[incoming.blockId] = incoming.data
                    pending.bytes += incoming.data.size
                }
                send(
                    ClipboardImageCodec.encodeBlockConfirm(
                        clipboardImageSeq++,
                        System.currentTimeMillis(),
                        incoming.id,
                        incoming.blockKey,
                        incoming.blockId,
                        ClipboardImageCodec.CB_SUCCEEDED,
                    ),
                )
                finishClipboardPayloadIfComplete(pending)
            }

            is ClipboardIncoming.FormatConfirm -> {
                val pending = pendingClipboardPayload
                if (pending != null && pending.blockKey == incoming.blockKey) {
                    if (incoming.err != ClipboardImageCodec.CB_SUCCEEDED ||
                        incoming.blockCount !in 0..ClipboardImageCodec.MAX_BLOCKS
                    ) {
                        pendingClipboardPayload = null
                    } else {
                        pending.blockCount = incoming.blockCount
                        finishClipboardPayloadIfComplete(pending)
                    }
                }
            }

            is ClipboardIncoming.BlockConfirm -> {
                val offered = offeredClipboardBytes
                if (offered != null && offeredClipboardKey == incoming.blockKey &&
                    incoming.blockId == offeredClipboardNextBlock - 1
                ) {
                    if (incoming.err == ClipboardImageCodec.CB_SUCCEEDED) {
                        sendNextOfferedClipboardBlock(currentRtc)
                    } else {
                        offeredClipboardNextBlock = 0
                    }
                }
            }

            is ClipboardIncoming.FileDescListConfirm -> {
                val receiver = clipboardFileReceiver
                if (receiver != null &&
                    incoming.id == receiver.listRequestId &&
                    incoming.taskId == receiver.taskId &&
                    incoming.err == ClipboardImageCodec.CB_SUCCEEDED &&
                    incoming.segmentCount in 1..128
                ) {
                    receiver.segmentCount = incoming.segmentCount
                    maybeFinishClipboardFileSegments(currentRtc, receiver)
                } else if (receiver != null && incoming.taskId == receiver.taskId) {
                    abortClipboardFileReceiver(currentRtc, sendCancel = false)
                }
            }

            is ClipboardIncoming.DescSegment -> {
                val receiver = clipboardFileReceiver
                val valid = receiver != null &&
                    receiver.taskId == incoming.taskId &&
                    incoming.segmentId in 1..128
                send(
                    ClipboardImageCodec.encodeDescSegmentConfirm(
                        seq = clipboardImageSeq++,
                        timestamp = System.currentTimeMillis(),
                        id = incoming.id,
                        taskId = incoming.taskId,
                        segmentId = incoming.segmentId,
                        err = if (valid) ClipboardImageCodec.CB_SUCCEEDED else ClipboardImageCodec.CB_FAILED,
                    ),
                )
                if (valid && receiver != null) {
                    val previous = receiver.segments[incoming.segmentId]
                    if (previous != null && previous != incoming.entries) {
                        abortClipboardFileReceiver(currentRtc, sendCancel = true)
                    } else {
                        receiver.segments[incoming.segmentId] = incoming.entries
                        maybeFinishClipboardFileSegments(currentRtc, receiver)
                    }
                }
            }

            is ClipboardIncoming.FileContentsConfirm -> {
                val receiver = clipboardFileReceiver
                if (receiver != null &&
                    incoming.id == receiver.pendingContentsRequestId &&
                    incoming.taskId == receiver.taskId
                ) {
                    receiver.pendingContentsRequestId = null
                    val entry = receiver.entries.getOrNull(receiver.index)
                    val valid = entry != null &&
                        incoming.err == ClipboardImageCodec.CB_SUCCEEDED &&
                        incoming.data.isNotEmpty() &&
                        incoming.data.size <= receiver.pendingRequestedLen &&
                        (incoming.posOffset == receiver.offset || incoming.posOffset == 0L) &&
                        (incoming.listIndex == receiver.index || incoming.listIndex == 0)
                    if (!valid || entry == null) {
                        abortClipboardFileReceiver(currentRtc, sendCancel = true)
                        return true
                    }
                    val written = runCatching {
                        receiver.output?.write(incoming.data)
                    }.isSuccess
                    if (!written) {
                        abortClipboardFileReceiver(currentRtc, sendCancel = true)
                        return true
                    }
                    receiver.offset += incoming.data.size
                    receiver.doneBytes += incoming.data.size
                    if (receiver.offset >= entry.size) {
                        receiver.output?.let { runCatching { it.close() } }
                        receiver.output = null
                        receiver.index += 1
                        receiver.offset = 0
                    }
                    advanceClipboardFileReceiver(currentRtc)
                }
            }

            is ClipboardIncoming.FileDescListAsk -> {
                val sender = clipboardFileSender
                if (sender == null) {
                    send(
                        ClipboardImageCodec.encodeFileDescListConfirm(
                            seq = clipboardImageSeq++,
                            timestamp = System.currentTimeMillis(),
                            id = incoming.id,
                            taskId = incoming.taskId,
                            segmentCount = 0,
                            err = ClipboardImageCodec.CB_FAILED,
                        ),
                    )
                } else {
                    sender.taskId = incoming.taskId
                    val segments = sender.entries.chunked(128)
                    send(
                        ClipboardImageCodec.encodeFileDescListConfirm(
                            seq = clipboardImageSeq++,
                            timestamp = System.currentTimeMillis(),
                            id = incoming.id,
                            taskId = incoming.taskId,
                            segmentCount = segments.size,
                            err = ClipboardImageCodec.CB_SUCCEEDED,
                        ),
                    )
                    segments.forEachIndexed { index, chunk ->
                        send(
                            ClipboardImageCodec.encodeDescSegment(
                                seq = clipboardImageSeq++,
                                timestamp = System.currentTimeMillis(),
                                id = clipboardImageRequestId++,
                                taskId = incoming.taskId,
                                segmentId = index + 1,
                                entries = chunk,
                            ),
                        )
                    }
                }
            }

            is ClipboardIncoming.FileContentsAsk -> {
                val sender = clipboardFileSender
                val data = if (sender != null && sender.taskId == incoming.taskId) {
                    runCatching { sendLocalClipboardFileContents(sender, incoming) }.getOrNull()
                } else {
                    null
                }
                send(
                    ClipboardImageCodec.encodeFileContentsConfirm(
                        seq = clipboardImageSeq++,
                        timestamp = System.currentTimeMillis(),
                        id = incoming.id,
                        taskId = incoming.taskId,
                        data = data ?: ByteArray(0),
                        err = if (data != null) {
                            ClipboardImageCodec.CB_SUCCEEDED
                        } else {
                            ClipboardImageCodec.CB_FAILED
                        },
                        posOffset = incoming.posOffset,
                        listIndex = incoming.listIndex,
                    ),
                )
            }

            is ClipboardIncoming.CancelAsk -> {
                val sender = clipboardFileSender
                if (sender != null && sender.taskId == incoming.taskId) clipboardFileSender = null
                send(
                    ClipboardImageCodec.encodeCancelConfirm(
                        seq = clipboardImageSeq++,
                        timestamp = System.currentTimeMillis(),
                        id = incoming.id,
                        taskId = incoming.taskId,
                        err = ClipboardImageCodec.CB_SUCCEEDED,
                    ),
                )
            }

            is ClipboardIncoming.AutoSaveComplete -> {
                send(
                    ClipboardImageCodec.encodeAutoSaveConfirm(
                        seq = clipboardImageSeq++,
                        timestamp = System.currentTimeMillis(),
                        id = incoming.id,
                        err = ClipboardImageCodec.CB_SUCCEEDED,
                    ),
                )
                clipboardFileSender = null
            }

            is ClipboardIncoming.CancelConfirm,
            is ClipboardIncoming.AutoSaveConfirm,
            is ClipboardIncoming.DescSegmentConfirm,
            -> Unit
        }
        return true
    }

    private fun startClipboardFileReceiver(
        currentRtc: UuRtcClient,
        offer: ClipboardIncoming.FormatList,
    ) {
        val taskId = 0x50000000 or (UUID.randomUUID().hashCode() and 0x0fffffff)
        val root = clipboardDropDirectory()
        val staging = File(root, ".staging-$taskId-${System.currentTimeMillis()}")
        if (!staging.mkdirs()) {
            return
        }
        val listRequestId = clipboardImageRequestId++
        clipboardFileReceiver = ClipboardFileReceiverState(
            taskId = taskId,
            autoSave = offer.autoSave,
            listRequestId = listRequestId,
            destination = root,
            staging = staging,
        )
        val sent = currentRtc.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            ClipboardImageCodec.encodeFileDescListAsk(
                seq = clipboardImageSeq++,
                timestamp = System.currentTimeMillis(),
                id = listRequestId,
                taskId = taskId,
            ),
        )
        OpsTrace.record(
            "clipboard_files_start",
            "task=$taskId;auto_save=${offer.autoSave};sent=$sent;dest=${root.name}",
        )
        if (!sent) abortClipboardFileReceiver(currentRtc, sendCancel = false)
    }

    private fun maybeFinishClipboardFileSegments(
        currentRtc: UuRtcClient,
        receiver: ClipboardFileReceiverState,
    ) {
        if (receiver.entries.isNotEmpty()) return
        val count = receiver.segmentCount ?: return
        if (receiver.segments.size != count) return
        for (i in 1..count) if (!receiver.segments.containsKey(i)) return
        val entries = receiver.segments.toSortedMap().values.flatten()
        if (entries.isEmpty() || entries.size > 10_000) {
            abortClipboardFileReceiver(currentRtc, sendCancel = true)
            return
        }
        val names = HashSet<String>()
        var total = 0L
        for (entry in entries) {
            val relative = safeClipboardRelativePath(entry.name)
            if (relative == null || !names.add(relative.lowercase())) {
                abortClipboardFileReceiver(currentRtc, sendCancel = true)
                return
            }
            if (entry.attributes and 0x400 != 0) {
                abortClipboardFileReceiver(currentRtc, sendCancel = true)
                return
            }
            if (entry.attributes and 0x10 == 0) {
                if (entry.size < 0 || entry.size > 2L * 1024 * 1024 * 1024) {
                    abortClipboardFileReceiver(currentRtc, sendCancel = true)
                    return
                }
                total += entry.size
                if (total > 2L * 1024 * 1024 * 1024) {
                    abortClipboardFileReceiver(currentRtc, sendCancel = true)
                    return
                }
            }
        }
        receiver.entries = entries
        receiver.totalBytes = total
        receiver.index = 0
        receiver.offset = 0
        receiver.segments.clear()
        advanceClipboardFileReceiver(currentRtc)
    }

    private fun advanceClipboardFileReceiver(currentRtc: UuRtcClient) {
        val receiver = clipboardFileReceiver ?: return
        if (receiver.pendingContentsRequestId != null) return
        if (receiver.entries.isEmpty()) return
        while (receiver.index < receiver.entries.size) {
            val entry = receiver.entries[receiver.index]
            val relative = safeClipboardRelativePath(entry.name) ?: run {
                abortClipboardFileReceiver(currentRtc, sendCancel = true)
                return
            }
            val target = File(receiver.staging, relative)
            if (entry.attributes and 0x10 != 0) {
                if (!target.exists() && !target.mkdirs()) {
                    abortClipboardFileReceiver(currentRtc, sendCancel = true)
                    return
                }
                receiver.index += 1
                receiver.offset = 0
                continue
            }
            if (receiver.output == null) {
                val parent = target.parentFile
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    abortClipboardFileReceiver(currentRtc, sendCancel = true)
                    return
                }
                receiver.output = runCatching { java.io.FileOutputStream(target, false) }.getOrNull()
                if (receiver.output == null) {
                    abortClipboardFileReceiver(currentRtc, sendCancel = true)
                    return
                }
            }
            if (entry.size == 0L) {
                receiver.output?.let { runCatching { it.close() } }
                receiver.output = null
                receiver.index += 1
                receiver.offset = 0
                continue
            }
            if (receiver.offset >= entry.size) {
                receiver.output?.let { runCatching { it.close() } }
                receiver.output = null
                receiver.index += 1
                receiver.offset = 0
                continue
            }
            val requested = minOf(65_536L, entry.size - receiver.offset)
                .coerceAtLeast(1L).toInt()
            val id = clipboardImageRequestId++
            receiver.pendingContentsRequestId = id
            receiver.pendingRequestedLen = requested
            val sent = currentRtc.sendProtobufText(
                UuRtcClient.TEXT_CHANNEL,
                ClipboardImageCodec.encodeFileContentsAsk(
                    seq = clipboardImageSeq++,
                    timestamp = System.currentTimeMillis(),
                    id = id,
                    taskId = receiver.taskId,
                    listIndex = receiver.index,
                    flags = 2,
                    posOffset = receiver.offset,
                    requestedLen = requested,
                ),
            )
            if (!sent) abortClipboardFileReceiver(currentRtc, sendCancel = true)
            return
        }
        finishClipboardFileReceiver(currentRtc, receiver)
    }

    private fun finishClipboardFileReceiver(
        currentRtc: UuRtcClient,
        receiver: ClipboardFileReceiverState,
    ) {
        receiver.output?.let { runCatching { it.close() } }
        receiver.output = null
        val roots = LinkedHashSet<String>()
        for (entry in receiver.entries) {
            val relative = safeClipboardRelativePath(entry.name) ?: continue
            roots += relative.substringBefore(File.separatorChar)
        }
        var savedCount = 0
        for (rootName in roots) {
            val source = File(receiver.staging, rootName)
            if (!source.exists()) continue
            val target = uniqueClipboardTarget(receiver.destination, rootName)
            val moved = runCatching { source.renameTo(target) }.getOrDefault(false)
            if (moved) {
                savedCount += receiver.entries.count { entry ->
                    val relative = safeClipboardRelativePath(entry.name)
                    relative != null && relative.substringBefore(File.separatorChar) == rootName
                }
            }
        }
        receiver.staging.deleteRecursively()
        val total = receiver.entries.size
        val autoSave = receiver.autoSave
        clipboardFileReceiver = null
        if (autoSave) {
            currentRtc.sendProtobufText(
                UuRtcClient.TEXT_CHANNEL,
                ClipboardImageCodec.encodeAutoSaveComplete(
                    seq = clipboardImageSeq++,
                    timestamp = System.currentTimeMillis(),
                    id = clipboardImageRequestId++,
                    totalCount = total,
                    successCount = savedCount,
                    firstName = receiver.entries.firstOrNull()?.name.orEmpty(),
                ),
            )
        }
        currentRtc.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            ClipboardImageCodec.encodeCancelAsk(
                seq = clipboardImageSeq++,
                timestamp = System.currentTimeMillis(),
                id = clipboardImageRequestId++,
                taskId = receiver.taskId,
            ),
        )
        OpsTrace.record(
            "clipboard_files_done",
            "task=${receiver.taskId};saved=$savedCount/$total;auto_save=$autoSave",
        )
        scope.launch {
            android.widget.Toast.makeText(
                appContext,
                "已接收 $savedCount 个文件到 ${receiver.destination.name}",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun abortClipboardFileReceiver(currentRtc: UuRtcClient?, sendCancel: Boolean) {
        val receiver = clipboardFileReceiver ?: return
        receiver.output?.let { runCatching { it.close() } }
        receiver.staging.deleteRecursively()
        clipboardFileReceiver = null
        if (sendCancel && currentRtc != null) {
            currentRtc.sendProtobufText(
                UuRtcClient.TEXT_CHANNEL,
                ClipboardImageCodec.encodeCancelAsk(
                    seq = clipboardImageSeq++,
                    timestamp = System.currentTimeMillis(),
                    id = clipboardImageRequestId++,
                    taskId = receiver.taskId,
                ),
            )
        }
    }

    private fun clipboardDropDirectory(): File {
        val downloads = runCatching {
            android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS,
            )
        }.getOrNull()
        val base = if (downloads != null && (downloads.exists() || downloads.mkdirs()) && downloads.canWrite()) {
            downloads
        } else {
            appContext.getExternalFilesDir(null) ?: appContext.filesDir
        }
        return File(base, "DuoRemoteDrop").apply { mkdirs() }
    }

    private fun uniqueClipboardTarget(root: File, name: String): File {
        if (!File(root, name).exists()) return File(root, name)
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        for (n in 1..9999) {
            val candidate = File(root, "$stem ($n)$ext")
            if (!candidate.exists()) return candidate
        }
        return File(root, "$stem-${System.currentTimeMillis()}$ext")
    }

    private fun safeClipboardRelativePath(raw: String): String? {
        if (raw.isEmpty() || raw.length > 4096) return null
        val parts = raw.split('/', '\\')
        if (parts.isEmpty() || parts.size > 64) return null
        val clean = ArrayList<String>(parts.size)
        for (part in parts) {
            if (part.isEmpty() || part == "." || part == "..") return null
            if (part.any { it == ':' || it == '\u0000' || it.code < 0x20 }) return null
            if (part.endsWith(' ') || part.endsWith('.')) return null
            clean += part
        }
        return clean.joinToString(File.separator)
    }

    private fun sendNextOfferedClipboardBlock(currentRtc: UuRtcClient) {
        val bytes = offeredClipboardBytes ?: return
        val blockId = offeredClipboardNextBlock
        if (blockId <= 0 || blockId > offeredClipboardBlockCount) return
        val offset = (blockId - 1) * ClipboardImageCodec.BLOCK_BYTES
        if (offset >= bytes.size) {
            offeredClipboardNextBlock = 0
            return
        }
        val end = minOf(offset + ClipboardImageCodec.BLOCK_BYTES, bytes.size)
        val key = offeredClipboardKey ?: return
        val sent = currentRtc.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            ClipboardImageCodec.encodeDataBlock(
                seq = clipboardImageSeq++,
                timestamp = System.currentTimeMillis(),
                id = clipboardImageRequestId++,
                blockKey = key,
                blockId = blockId,
                data = bytes.copyOfRange(offset, end),
            ),
        )
        OpsTrace.record("clipboard_image_block", "block=$blockId/$offeredClipboardBlockCount;sent=$sent")
        if (sent) {
            offeredClipboardNextBlock = blockId + 1
        } else {
            offeredClipboardNextBlock = 0
        }
    }

    private fun finishClipboardPayloadIfComplete(pending: PendingClipboardPayload) {
        val count = pending.blockCount ?: return
        if (count <= 0 || pending.parts.size != count) return
        for (i in 1..count) if (!pending.parts.containsKey(i)) return
        val bytes = java.io.ByteArrayOutputStream(pending.bytes).apply {
            for (i in 1..count) write(pending.parts[i] ?: ByteArray(0))
        }.toByteArray()
        pendingClipboardPayload = null
        if (pending.format == ClipboardImageCodec.FORMAT_UNICODE_TEXT) {
            val text = ClipboardImageCodec.decodeUtf16Le(bytes) ?: return
            if (text.isEmpty() || text.length > ClipboardCodec.MAX_TEXT_LENGTH) return
            if (text == lastClipboardText) return
            lastClipboardText = text
            ignoreClipboardChange = true
            runCatching {
                clipboardManager?.setPrimaryClip(ClipData.newPlainText("DuoRemote", text))
            }
            scope.launch {
                delay(500)
                ignoreClipboardChange = false
            }
            OpsTrace.record("clipboard_text_pull", "chars=${text.length}")
            return
        }
        val image = ClipboardImageCodec.dibToImage(bytes) ?: return
        publishClipboardImage(image)
    }

    private fun publishClipboardImage(image: ClipboardImageCodec.ImageData) {
        val bitmap = runCatching {
            Bitmap.createBitmap(image.argb, image.width, image.height, Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: return
        val file = File(File(appContext.cacheDir, "clipboard").apply { mkdirs() }, "remote-clipboard.png")
        val written = runCatching {
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }.getOrDefault(false)
        bitmap.recycle()
        if (!written) return
        val uri = runCatching {
            FileProvider.getUriForFile(appContext, appContext.packageName + ".files", file)
        }.getOrNull() ?: return
        ignoreClipboardChange = true
        lastClipboardText = null
        runCatching {
            clipboardManager?.setPrimaryClip(ClipData.newUri(appContext.contentResolver, "DuoRemote", uri))
        }
        scope.launch {
            delay(500)
            ignoreClipboardChange = false
        }
        OpsTrace.record("clipboard_image_received", "size=${image.width}x${image.height}")
    }

    private fun offerLocalClipboardFiles(uris: List<Uri>): Boolean {
        if (uris.isEmpty() || uris.size > 1000) return false
        val entries = ArrayList<ClipboardFileEntry>(uris.size)
        val acceptedUris = ArrayList<Uri>(uris.size)
        for (uri in uris) {
            val resolver = appContext.contentResolver
            var name: String? = null
            var size = -1L
            runCatching {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                    }
                }
            }
            if (name == null) name = uri.lastPathSegment?.substringAfterLast('/')
            val clean = name?.let { sanitizeClipboardFileName(it) } ?: continue
            if (size < 0L) continue
            entries += ClipboardFileEntry(clean, 128, System.currentTimeMillis(), size)
            acceptedUris += uri
        }
        if (entries.isEmpty()) return false
        abortClipboardFileReceiver(rtc, sendCancel = true)
        clipboardFileSender = ClipboardFileSenderState(
            entries = entries,
            uris = acceptedUris,
            taskId = null,
        )
        val sent = rtc?.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            ClipboardImageCodec.encodeFormatList(
                seq = clipboardImageSeq++,
                timestamp = System.currentTimeMillis(),
                id = clipboardImageRequestId++,
                formatIds = listOf(
                    ClipboardImageCodec.FORMAT_FILE_GROUP_DESCRIPTOR,
                    ClipboardImageCodec.FORMAT_FILE_CONTENTS,
                ),
                formatNames = listOf("FileGroupDescriptorW", "FileContents"),
                hasAction = 0,
            ),
        ) == true
        OpsTrace.record("clipboard_files_offer", "items=${entries.size};sent=$sent")
        if (!sent) clipboardFileSender = null
        return sent
    }

    private fun sanitizeClipboardFileName(raw: String): String? {
        val trimmed = raw.trim().replace(Regex("""[\\/:*?"<>|\u0000-\u001f]"""), "_")
        if (trimmed.isEmpty() || trimmed == "." || trimmed == ".." || trimmed.length > 255) return null
        return trimmed
    }

    private fun sendLocalClipboardFileContents(
        sender: ClipboardFileSenderState,
        incoming: ClipboardIncoming.FileContentsAsk,
    ): ByteArray? {
        val uri = sender.uris.getOrNull(incoming.listIndex) ?: return null
        val entry = sender.entries.getOrNull(incoming.listIndex) ?: return null
        if (incoming.flags == 1) {
            val out = java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            out.putLong(entry.size)
            return out.array()
        }
        if (incoming.flags != 2 || incoming.requestedLen <= 0 || incoming.requestedLen > 65536) return null
        if (incoming.posOffset < 0 || incoming.posOffset > entry.size) return null
        val length = minOf(incoming.requestedLen.toLong(), entry.size - incoming.posOffset)
            .coerceAtLeast(0L).toInt()
        if (length == 0) return ByteArray(0)
        val input = runCatching { appContext.contentResolver.openInputStream(uri) }.getOrNull() ?: return null
        return input.use { stream ->
            var remaining = incoming.posOffset
            while (remaining > 0L) {
                val skipped = runCatching { stream.skip(remaining) }.getOrDefault(0L)
                if (skipped > 0L) {
                    remaining -= skipped
                } else if (stream.read() >= 0) {
                    remaining -= 1L
                } else {
                    return null
                }
            }
            val data = ByteArray(length)
            var read = 0
            while (read < length) {
                val count = runCatching { stream.read(data, read, length - read) }.getOrElse { -1 }
                if (count <= 0) break
                read += count
            }
            if (read == 0) null else data.copyOf(read)
        }
    }

    private fun readLocalClipboardImage(uri: android.net.Uri): ClipboardImageCodec.ImageData? {
        val resolver = appContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null
        var sample = 1
        while (width.toLong() * height.toLong() / (sample.toLong() * sample.toLong()) >
            ClipboardImageCodec.MAX_IMAGE_PIXELS && sample < 16
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull() ?: return null
        if (bitmap.width.toLong() * bitmap.height.toLong() > ClipboardImageCodec.MAX_IMAGE_PIXELS) {
            bitmap.recycle()
            return null
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val result = ClipboardImageCodec.ImageData(bitmap.width, bitmap.height, pixels)
        bitmap.recycle()
        return result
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
            val peer = UuRtcClient(
                appContext,
                eglContext(),
                rtcListener(run),
                preferredCodec = desiredCodec,
            )
            rtc = peer
            setState(SessionStage.CONNECTING, "正在建立音视频通道…")
            peer.start(grant, roomIceServers)
            peer.setAudioPlayout(audioPlayback)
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
                    "ids=${screens.ids.joinToString("/")};current=${screens.current};" +
                        "types=${screens.screens.joinToString("/") { it.screenType.toString() }}",
                )
                scope.launch(Dispatchers.Main.immediate) {
                    remoteScreens = screens.screens
                    currentRemoteScreenId = screens.current
                    val activeScreen = screens.screens.firstOrNull { it.id == screens.current }
                    val active = activeScreen?.isSuper == true
                    if (active) {
                        superRpcActive = true
                    } else if (!superScreenPending) {
                        superRpcActive = false
                    }
                    finishVirtualDisplayIfObserved()
                    val wasSuper = previousScreenWasSuper
                    previousScreenWasSuper = active
                    val targetScreen = pendingScreenSwitchId
                    if (targetScreen != null && screens.current == targetScreen) {
                        pendingScreenSwitchId = null
                        screenSwitching = false
                        screenSwitchError = null
                        screenSwitchTimeoutJob?.cancel()
                        screenSwitchTimeoutJob = null
                        // Host may keep the previous capture resolution when switching screens;
                        // ask it to follow the new screen's native mode so the desktop is not cropped.
                        scope.launch {
                            delay(250)
                            if (pendingScreenSwitchId == null && currentRemoteScreenId == targetScreen) {
                                applyPhysicalScreenCapture()
                            }
                        }
                    }
                    if (wasSuper && !active) {
                        scope.launch {
                            delay(300)
                            if (!superScreenActive) applyPhysicalScreenCapture()
                        }
                    }
                    if (superScreenPending && superScreenRequestedEnter == active) {
                        val entering = superScreenRequestedEnter == true
                        superScreenPending = false
                        superScreenRequestedEnter = null
                        superScreenError = null
                        superScreenTimeoutJob?.cancel()
                        superScreenTimeoutJob = null
                        if (entering) {
                            // Apply the chosen super-screen resolution/scale/fps after the
                            // host exposes the new screen; saved host display preferences may
                            // otherwise ignore the values carried by EnterSuperScreenRequest.
                            applySuperScreenDisplay(
                                superDesiredResolution,
                                superDesiredScale,
                                superDesiredQuality,
                                superDesiredBitrate,
                                superDesiredFps,
                            )
                        }
                    }
                    maybeRequestVideoTrack(screens.screens, screens.current)
                }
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
            val hostMetrics = runCatching { SystemMetricsCodec.parseGeneral(bytes) }.getOrNull()
            if (hostMetrics != null) {
                OpsTrace.record(
                    "host_metrics",
                    "win_os=${hostMetrics.winOsVersion};touch=${hostMetrics.supportTouch};" +
                        "sound=${hostMetrics.systemSoundSupport}",
                )
                scope.launch(Dispatchers.Main.immediate) {
                    hostGeneral = hostMetrics
                }
                return
            }
            val privacyState = runCatching { SystemStateCodec.parsePrivateScreen(bytes) }.getOrNull()
            if (privacyState != null) {
                OpsTrace.record(
                    "privacy_state",
                    "code=${privacyState.errorCode};" +
                        "req=${privacyState.requestedMode};cur=${privacyState.currentMode}",
                )
                if (privacyState.errorCode == 0 &&
                    privacyState.currentMode in PrivacyScreenCodec.MODE_OFF..PrivacyScreenCodec.MODE_SCREEN_OFF
                ) {
                    val current = privacyState.currentMode
                    scope.launch(Dispatchers.Main.immediate) {
                        privacyMode = current
                        privacyKnown = true
                    }
                }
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
        val videoTrackResponse = runCatching { SuperScreenCodec.parseVideoTrackResponse(bytes) }.getOrNull()
        if (videoTrackResponse != null) {
            pendingVideoTrackRpcs.remove(videoTrackResponse.requestId)
            OpsTrace.record(
                "video_track_ack",
                "id=${videoTrackResponse.requestId};error=${videoTrackResponse.errorCode}",
            )
            return true
        }
        val privacyResponse = runCatching { PrivacyScreenCodec.parseResponse(bytes) }.getOrNull()
        if (privacyResponse != null) {
            val requested = pendingPrivacyRpcs.remove(privacyResponse.requestId)
            if (requested != null) {
                privacyTimeoutJob?.cancel()
                privacyTimeoutJob = null
                OpsTrace.record(
                    "privacy_ack",
                    "id=${privacyResponse.requestId};code=${privacyResponse.errorCode};" +
                        "req=${privacyResponse.requestedMode};cur=${privacyResponse.currentMode}",
                )
                scope.launch(Dispatchers.Main.immediate) {
                    privacyPending = false
                    privacyRequestedMode = null
                    val current = privacyResponse.currentMode
                        .takeIf { it in PrivacyScreenCodec.MODE_OFF..PrivacyScreenCodec.MODE_SCREEN_OFF }
                    val echoed = privacyResponse.requestedMode
                        .takeIf { it in PrivacyScreenCodec.MODE_OFF..PrivacyScreenCodec.MODE_SCREEN_OFF }
                        ?: requested
                    if (current != null) {
                        privacyMode = current
                        privacyKnown = true
                    } else {
                        privacyKnown = false
                    }
                    privacyNotice = when {
                        privacyResponse.errorCode != 0 ->
                            "电脑未完成屏幕保护设置（错误 ${privacyResponse.errorCode}）"

                        echoed != requested ->
                            "电脑返回的请求模式不一致，请核对当前屏幕状态"

                        current == null ->
                            "电脑已接受请求，但未返回实际模式，请核对显示器"

                        requested == PrivacyScreenCodec.MODE_SCREEN_OFF &&
                            current == PrivacyScreenCodec.MODE_PRIVACY ->
                            "关闭显示屏未生效，电脑已回退到隐私保护"

                        current != requested ->
                            "电脑当前模式与请求不同，请核对显示器"

                        current == PrivacyScreenCodec.MODE_OFF -> "已关闭屏幕保护"
                        current == PrivacyScreenCodec.MODE_PRIVACY -> "已开启隐私保护"
                        else -> "已关闭显示屏，请确认实际效果"
                    }
                }
            }
            return true
        }
        val virtualResponse = runCatching { SuperScreenCodec.parseVirtualDisplayResponse(bytes) }.getOrNull()
        if (virtualResponse != null) {
            val expectedCreate = pendingVirtualRpcs.remove(virtualResponse.requestId)
            if (expectedCreate != null) {
                OpsTrace.record(
                    "virtual_display_ack",
                    "id=${virtualResponse.requestId};create=$expectedCreate;error=${virtualResponse.errorCode}",
                )
                scope.launch(Dispatchers.Main.immediate) {
                    if (virtualResponse.errorCode != 0) {
                        virtualDisplayPending = false
                        virtualOpAccepted = false
                        virtualOpTimeoutJob?.cancel()
                        virtualOpTimeoutJob = null
                        virtualDisplayError = if (expectedCreate) {
                            "创建虚拟屏失败（错误 ${virtualResponse.errorCode}）"
                        } else {
                            "删除虚拟屏失败（错误 ${virtualResponse.errorCode}）"
                        }
                    } else {
                        virtualOpAccepted = true
                        finishVirtualDisplayIfObserved()
                    }
                }
            }
            return true
        }
        val superResponse = runCatching { SuperScreenCodec.parseResponse(bytes) }.getOrNull()
        if (superResponse != null) {
            val expectedEnter = pendingSuperScreenRpcs.remove(superResponse.requestId)
            if (expectedEnter != null) {
                OpsTrace.record(
                    "super_screen_ack",
                    "id=${superResponse.requestId};enter=$expectedEnter;error=${superResponse.errorCode}",
                )
                scope.launch(Dispatchers.Main.immediate) {
                    if (superResponse.errorCode != 0) {
                        superScreenPending = false
                        superScreenRequestedEnter = null
                        superScreenTimeoutJob?.cancel()
                        superScreenTimeoutJob = null
                        superScreenError = if (expectedEnter) {
                            "进入超级屏失败（错误 ${superResponse.errorCode}）"
                        } else {
                            "退出超级屏失败（错误 ${superResponse.errorCode}）"
                        }
                    } else {
                        superRpcActive = expectedEnter
                        if (expectedEnter) {
                            if (superScreenPending && superScreenRequestedEnter == true) {
                                superScreenPending = false
                                superScreenRequestedEnter = null
                                superScreenError = null
                                superScreenTimeoutJob?.cancel()
                                superScreenTimeoutJob = null
                                // Apply resolution/scale once the host has accepted the switch.
                                // screen_id -1 lets the host target its sole active screen if
                                // the Main 7 screen list has not been refreshed yet.
                                scope.launch {
                                    delay(180)
                                    if (superScreenActive) {
                                        applySuperScreenDisplay(
                                            superDesiredResolution,
                                            superDesiredScale,
                                            superDesiredQuality,
                                            superDesiredBitrate,
                                            superDesiredFps,
                                        )
                                    }
                                }
                            }
                        } else {
                            if (superScreenPending && superScreenRequestedEnter == false) {
                                superScreenPending = false
                                superScreenRequestedEnter = null
                                superScreenError = null
                                superScreenTimeoutJob?.cancel()
                                superScreenTimeoutJob = null
                            }
                            scope.launch {
                                delay(220)
                                if (!superScreenActive) applyPhysicalScreenCapture()
                            }
                        }
                    }
                }
                return true
            }
        }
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
            sendAutoLockSetting(lockOnDisconnect, "protocol_ready")
            rtc?.sendProtobufText(
                UuRtcClient.TEXT_CHANNEL,
                SystemMetricsCodec.encodeGeneralRequest(
                    protocolSequence++,
                    System.currentTimeMillis(),
                ),
            )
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

    /**
     * Enter/exit the host's Super Screen (超级屏). The host closes its physical display and
     * captures into the single remote window; the RPC is acknowledged first and the new screen
     * list (screen_type=2) arrives when the switch actually takes effect.
     */
    fun requestSuperScreen(
        enabled: Boolean,
        resolution: String = "follow",
        scalePercent: Int = 100,
        quality: String = "hd",
        bitrateMbps: Int = 0,
        fps: Int = 60,
    ): Boolean {
        if (viewOnly) {
            superScreenError = "仅观看模式下不能切换超级屏"
            return false
        }
        if (superScreenPending) {
            superScreenError = "正在切换屏幕，请稍候"
            return false
        }
        val rtcClient = rtc
        if (rtcClient == null) {
            superScreenError = "会话未连接"
            return false
        }
        val current = remoteScreens.firstOrNull { it.id == currentRemoteScreenId }
            ?: remoteScreens.firstOrNull()
        if (enabled && current == null) {
            superScreenError = "正在等待远端屏幕信息"
            return false
        }
        if (enabled == superScreenActive) {
            superScreenError = if (enabled) "已处于超级屏" else "当前未处于超级屏"
            return false
        }
        val currentWidth = current?.width?.takeIf { it >= 320 } ?: 1920
        val currentHeight = current?.height?.takeIf { it >= 200 } ?: 1080
        val (width, height) = when (resolution) {
            "1920x1080" -> 1920 to 1080
            "2560x1440" -> 2560 to 1440
            "3840x2160" -> 3840 to 2160
            else -> currentWidth to currentHeight
        }
        // dpi_scale is a scaling percentage (100/125/150), matching EnterSuperScreenRequest.
        val dpi = scalePercent.coerceIn(100, 300)
        superDesiredResolution = resolution
        superDesiredFps = fps
        superDesiredScale = scalePercent
        superDesiredQuality = quality
        superDesiredBitrate = bitrateMbps
        val requestId = controlRequestId++
        val seq = protocolSequence++
        val timestamp = System.currentTimeMillis()
        val payload = if (enabled) {
            SuperScreenCodec.encodeEnter(seq, timestamp, requestId, width, height, dpi)
        } else {
            SuperScreenCodec.encodeQuit(seq, timestamp, requestId)
        }
        pendingSuperScreenRpcs[requestId] = enabled
        superScreenPending = true
        superScreenRequestedEnter = enabled
        superScreenError = null
        val sent = rtcClient.sendProtobufText(UuRtcClient.TEXT_CHANNEL, payload)
        if (!sent) {
            pendingSuperScreenRpcs.remove(requestId)
            superScreenPending = false
            superScreenRequestedEnter = null
            superScreenError = "控制通道未就绪"
            return false
        }
        superScreenTimeoutJob?.cancel()
        superScreenTimeoutJob = scope.launch {
            delay(20_000)
            if (superScreenPending && superScreenRequestedEnter == enabled) {
                superScreenPending = false
                superScreenRequestedEnter = null
                superScreenError = "切换屏幕超时，请稍后重试"
            }
        }
        OpsTrace.record(
            "super_screen_req",
            "id=$requestId;enter=$enabled;width=$width;height=$height;dpi=$dpi;fps=$fps",
        )
        return true
    }

    /**
     * Resizes / rescales the active super screen through CaptureSettingRequest (RPC field 2).
     * Sent on TEXT with PPID 51, matching the official runtime settings channel.
     */
    fun applySuperScreenDisplay(
        resolution: String,
        scalePercent: Int,
        quality: String = "hd",
        bitrateMbps: Int = 0,
        fps: Int = 60,
    ): Boolean {
        superDesiredResolution = resolution
        superDesiredScale = scalePercent
        superDesiredFps = fps
        superDesiredQuality = quality
        superDesiredBitrate = bitrateMbps
        val rtcClient = rtc ?: return false
        val current = remoteScreens.firstOrNull { it.id == currentRemoteScreenId }
            ?: remoteScreens.firstOrNull()
        val observedSuper = current?.isSuper == true
        // -1 is the official single-active-screen sentinel: valid when the screen list has
        // not yet refreshed to expose the newly created super screen.
        val screenId = if (observedSuper || (!superScreenActive && currentRemoteScreenId >= 0)) {
            currentRemoteScreenId
        } else {
            -1
        }
        val explicit = resolution != "follow"
        val (width, height) = when (resolution) {
            "1920x1080" -> 1920 to 1080
            "2560x1440" -> 2560 to 1440
            "3840x2160" -> 3840 to 2160
            else -> 0 to 0
        }
        val dpi = scalePercent.coerceIn(100, 300)
        screenDesiredQuality = quality
        screenDesiredBitrate = bitrateMbps
        screenDesiredFps = fps
        val qualityValue = when (quality) {
            "smooth" -> 1
            "standard" -> 2
            "bluray" -> 4
            else -> 3
        }
        val requestId = controlRequestId++
        pendingControlRpcs.add(requestId)
        val sent = rtcClient.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            SuperScreenCodec.encodeCaptureSetting(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                requestId = requestId,
                screenId = screenId,
                fps = fps,
                quality = qualityValue,
                cursorCapture = hostCursorCaptureRequested,
                width = if (explicit) width else 0,
                height = if (explicit) height else 0,
                resolutionType = if (explicit) 4 else 0,
                dpi = dpi,
                bitrateMbps = bitrateMbps,
                chromaFormat = if (desiredTrueColor) 3 else 1,
                enableHdr = desiredHdr,
                codecType = if (desiredCodec == "h265") 2 else 1,
            ),
        )
        if (!sent) pendingControlRpcs.remove(requestId)
        OpsTrace.record(
            "super_display_rpc",
            "id=$requestId;screen=$screenId;res=$resolution;dpi=$dpi;fps=$fps;sent=$sent",
        )
        return sent
    }

    /** Creates an extra virtual display on the host (RPC 12). */
    fun createVirtualDisplay(width: Int = 1920, height: Int = 1080): Boolean {
        if (viewOnly) {
            virtualDisplayError = "仅观看模式下不能创建虚拟屏"
            return false
        }
        if (superScreenActive) {
            virtualDisplayError = "请先退出超级屏再创建虚拟屏"
            return false
        }
        if (virtualDisplayPending) {
            virtualDisplayError = "正在处理虚拟屏请求，请稍候"
            return false
        }
        val screens = remoteScreens
        val virtualCount = screens.count { it.screenType == 1 }
        if (virtualCount >= 3) {
            virtualDisplayError = "虚拟屏数量已达上限（3）"
            return false
        }
        if (screens.size >= 5) {
            virtualDisplayError = "屏幕总数已达上限（5）"
            return false
        }
        val rtcClient = rtc ?: run {
            virtualDisplayError = "会话未连接"
            return false
        }
        val requestId = controlRequestId++
        val sent = rtcClient.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            SuperScreenCodec.encodeCreateVirtualDisplay(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                requestId = requestId,
                width = width.coerceIn(640, 7680),
                height = height.coerceIn(360, 4320),
                count = 1,
            ),
        )
        if (!sent) {
            virtualDisplayError = "控制通道未就绪"
            return false
        }
        pendingVirtualRpcs[requestId] = true
        virtualOpCreate = true
        virtualOpAccepted = false
        virtualOpBeforeIds = screens.map { it.id }.toSet()
        virtualOpTargetId = null
        virtualDisplayPending = true
        virtualDisplayError = null
        scheduleVirtualTimeout()
        OpsTrace.record(
            "virtual_display_create_req",
            "id=$requestId;width=$width;height=$height;before=${screens.size}",
        )
        return true
    }

    /** Removes a host virtual display (RPC 13). */
    fun removeVirtualDisplay(screenId: Int): Boolean {
        if (viewOnly) {
            virtualDisplayError = "仅观看模式下不能删除虚拟屏"
            return false
        }
        if (superScreenActive) {
            virtualDisplayError = "请先退出超级屏再删除虚拟屏"
            return false
        }
        if (virtualDisplayPending) {
            virtualDisplayError = "正在处理虚拟屏请求，请稍候"
            return false
        }
        val target = remoteScreens.firstOrNull { it.id == screenId }
        if (target == null || target.screenType != 1) {
            virtualDisplayError = "未找到可删除的虚拟屏"
            return false
        }
        val rtcClient = rtc ?: run {
            virtualDisplayError = "会话未连接"
            return false
        }
        val requestId = controlRequestId++
        val sent = rtcClient.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            SuperScreenCodec.encodeRemoveVirtualDisplay(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                requestId = requestId,
                screenIds = listOf(screenId),
            ),
        )
        if (!sent) {
            virtualDisplayError = "控制通道未就绪"
            return false
        }
        pendingVirtualRpcs[requestId] = false
        virtualOpCreate = false
        virtualOpAccepted = false
        virtualOpBeforeIds = remoteScreens.map { it.id }.toSet()
        virtualOpTargetId = screenId
        virtualDisplayPending = true
        virtualDisplayError = null
        scheduleVirtualTimeout()
        OpsTrace.record("virtual_display_remove_req", "id=$requestId;screen=$screenId")
        return true
    }

    private fun scheduleVirtualTimeout() {
        virtualOpTimeoutJob?.cancel()
        virtualOpTimeoutJob = scope.launch {
            delay(15_000)
            if (virtualDisplayPending) {
                virtualDisplayPending = false
                virtualOpAccepted = false
                virtualOpTargetId = null
                pendingVirtualRpcs.clear()
                virtualDisplayError = if (virtualOpCreate) {
                    "创建虚拟屏超时，请重试"
                } else {
                    "删除虚拟屏超时，请重试"
                }
            }
        }
    }

    /**
     * Requests the WebRTC video track that matches the currently selected screen when the host
     * advertises multiple distinct video tracks (`video_track_index` on Main 7).
     */
    private fun maybeRequestVideoTrack(screens: List<RemoteScreen>, currentId: Int) {
        val current = screens.firstOrNull { it.id == currentId } ?: return
        val track = current.videoTrackIndex
        if (track < 0) return
        val distinct = screens.map { it.videoTrackIndex }.filter { it >= 0 }.distinct()
        if (distinct.size <= 1 && track == 0) return
        val key = "$currentId:$track"
        if (lastRequestedVideoTrackKey == key) return
        val currentRtc = rtc ?: return
        val requestId = controlRequestId++
        val sent = currentRtc.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            SuperScreenCodec.encodeSendVideoTrack(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                requestId = requestId,
                trackIndices = listOf(track),
            ),
        )
        if (sent) {
            lastRequestedVideoTrackKey = key
            pendingVideoTrackRpcs.add(requestId)
        }
        OpsTrace.record("video_track_req", "id=$requestId;screen=$currentId;track=$track;sent=$sent")
    }

    /** Completes the pending virtual-display operation once the host's screen list reflects it. */
    private fun finishVirtualDisplayIfObserved() {
        if (!virtualDisplayPending || !virtualOpAccepted) return
        if (virtualOpCreate) {
            val newScreen = remoteScreens.firstOrNull {
                it.screenType == 1 && it.id !in virtualOpBeforeIds
            }
            if (newScreen == null) return
            virtualOpTargetId = newScreen.id
        } else {
            val targetId = virtualOpTargetId ?: return
            if (remoteScreens.any { it.id == targetId }) return
        }
        virtualDisplayPending = false
        virtualOpAccepted = false
        virtualOpTimeoutJob?.cancel()
        virtualOpTimeoutJob = null
        virtualDisplayError = null
        virtualOpTargetId = null
        virtualOpBeforeIds = emptySet()
        OpsTrace.record("virtual_display_done", "target=${virtualOpTargetId}")
    }

    /** Switches the captured physical/virtual screen when not in super-screen mode. */
    fun selectRemoteScreen(
        screenId: Int,
        quality: String = "hd",
        bitrateMbps: Int = 0,
        fps: Int = 60,
        orientation: String = "auto",
    ): Boolean {
        if (viewOnly) {
            screenSwitchError = "仅观看模式下不能切换屏幕"
            return false
        }
        if (superScreenActive) {
            screenSwitchError = "请先退出超级屏再切换屏幕"
            return false
        }
        if (screenSwitching) {
            screenSwitchError = "正在切换屏幕，请稍候"
            return false
        }
        val target = remoteScreens.firstOrNull { it.id == screenId }
        if (target == null) {
            screenSwitchError = "屏幕列表尚未就绪"
            return false
        }
        if (target.isSuper) {
            screenSwitchError = "请从超级屏开关进入超级屏"
            return false
        }
        val rtcClient = rtc ?: return false
        if (screenId == currentRemoteScreenId) {
            return true
        }
        val qualityValue = when (quality) {
            "smooth" -> 1
            "standard" -> 2
            "bluray" -> 4
            else -> 3
        }
        val requestId = controlRequestId++
        pendingControlRpcs.add(requestId)
        pendingScreenSwitchId = screenId
        screenSwitching = true
        screenSwitchError = null
        val sent = rtcClient.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            SuperScreenCodec.encodeSelectScreen(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                requestId = requestId,
                screenId = screenId,
                fps = fps,
                quality = qualityValue,
                cursorCapture = hostCursorCaptureRequested,
                bitrateMbps = bitrateMbps,
                chromaFormat = if (desiredTrueColor) 3 else 1,
                enableHdr = desiredHdr,
                codecType = if (desiredCodec == "h265") 2 else 1,
            ),
        )
        if (!sent) {
            pendingControlRpcs.remove(requestId)
            pendingScreenSwitchId = null
            screenSwitching = false
            screenSwitchError = "控制通道未就绪"
            return false
        }
        screenSwitchTimeoutJob?.cancel()
        screenSwitchTimeoutJob = scope.launch {
            delay(15_000)
            if (screenSwitching && pendingScreenSwitchId == screenId) {
                screenSwitching = false
                pendingScreenSwitchId = null
                screenSwitchError = "切换屏幕超时，请重试"
            }
        }
        OpsTrace.record("screen_switch_req", "id=$requestId;screen=$screenId;fps=$fps")
        return true
    }

    /**
     * Re-requests the current physical/virtual screen at its native mode (follow-remote) so
     * switching screens or leaving super screen never leaves the desktop cropped to an old size.
     */
    private fun applyPhysicalScreenCapture(): Boolean {
        val rtcClient = rtc ?: return false
        val observed = remoteScreens.firstOrNull { it.id == currentRemoteScreenId }
        val screenId = if (observed?.isSuper == true || currentRemoteScreenId < 0) {
            -1
        } else {
            currentRemoteScreenId
        }
        val qualityValue = when (screenDesiredQuality) {
            "smooth" -> 1
            "standard" -> 2
            "bluray" -> 4
            else -> 3
        }
        val requestId = controlRequestId++
        pendingControlRpcs.add(requestId)
        val sent = rtcClient.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            SuperScreenCodec.encodeCaptureSetting(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                requestId = requestId,
                screenId = screenId,
                fps = screenDesiredFps,
                quality = qualityValue,
                cursorCapture = hostCursorCaptureRequested,
                width = 0,
                height = 0,
                resolutionType = 3,
                dpi = 0,
                bitrateMbps = screenDesiredBitrate,
                chromaFormat = if (desiredTrueColor) 3 else 1,
                enableHdr = desiredHdr,
                codecType = if (desiredCodec == "h265") 2 else 1,
            ),
        )
        if (!sent) pendingControlRpcs.remove(requestId)
        OpsTrace.record("screen_native_rpc", "id=$requestId;screen=$screenId;sent=$sent")
        return sent
    }

    private fun resetSuperScreenState() {
        superScreenTimeoutJob?.cancel()
        superScreenTimeoutJob = null
        pendingSuperScreenRpcs.clear()
        superScreenRequestedEnter = null
        superScreenPending = false
        superScreenError = null
        screenSwitchTimeoutJob?.cancel()
        screenSwitchTimeoutJob = null
        pendingScreenSwitchId = null
        screenSwitching = false
        screenSwitchError = null
        superRpcActive = false
        virtualOpTimeoutJob?.cancel()
        virtualOpTimeoutJob = null
        pendingVirtualRpcs.clear()
        virtualOpAccepted = false
        virtualOpTargetId = null
        virtualOpBeforeIds = emptySet()
        virtualDisplayPending = false
        virtualDisplayError = null
        remoteScreens = emptyList()
        currentRemoteScreenId = -1
        previousScreenWasSuper = false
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

    /**
     * SimpleAction 19 SET_AUTO_LOCK: value 2 = enabled, 1 = disabled. Sent once the
     * control handshake is ready and again whenever the local preference changes.
     */
    private fun sendAutoLockSetting(enabled: Boolean, reason: String) {
        val currentRtc = rtc ?: return
        val sent = currentRtc.sendBinary(
            UuRtcClient.CONTROL_CHANNEL,
            FileTransferCodec.encodeAction(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                action = 19,
                value = if (enabled) 2 else 1,
            ),
        )
        OpsTrace.record("auto_lock_action", "enabled=$enabled;$reason;sent=$sent")
    }

    /**
     * RpcRequest field 7 PrivateScreenSetting: mode 1 off, 2 normal privacy, 3 enhanced
     * (host screen off). The response is acknowledged asynchronously by PrivacyScreenCodec.
     */
    fun setPrivacyMode(mode: Int): Boolean {
        if (mode !in PrivacyScreenCodec.MODE_OFF..PrivacyScreenCodec.MODE_SCREEN_OFF) {
            privacyNotice = "无效的屏幕保护模式"
            return false
        }
        if (privacyPending) {
            privacyNotice = "正在等待电脑确认屏幕保护模式…"
            return false
        }
        val currentRtc = rtc ?: run {
            privacyNotice = "会话未连接"
            return false
        }
        val requestId = controlRequestId++
        val sent = currentRtc.sendProtobufText(
            UuRtcClient.TEXT_CHANNEL,
            PrivacyScreenCodec.encodeSetting(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                requestId = requestId,
                mode = mode,
            ),
        )
        if (!sent) {
            privacyNotice = "控制通道未就绪，无法设置屏幕保护"
            return false
        }
        pendingPrivacyRpcs[requestId] = mode
        privacyRequestedMode = mode
        privacyPending = true
        privacyNotice = "正在等待电脑确认屏幕保护模式…"
        privacyTimeoutJob?.cancel()
        privacyTimeoutJob = scope.launch {
            delay(10_000)
            if (pendingPrivacyRpcs.containsKey(requestId)) {
                pendingPrivacyRpcs.remove(requestId)
                if (privacyRequestedMode == mode) {
                    privacyPending = false
                    privacyNotice = "电脑未确认屏幕保护模式，请检查主机版本和权限"
                }
            }
        }
        OpsTrace.record("privacy_request", "id=$requestId;mode=$mode")
        return true
    }

    private fun resetPrivacyState() {
        privacyTimeoutJob?.cancel()
        privacyTimeoutJob = null
        pendingPrivacyRpcs.clear()
        privacyRequestedMode = null
        privacyPending = false
        privacyKnown = false
        privacyMode = PrivacyScreenCodec.MODE_OFF
        privacyNotice = null
    }

    /**
     * Sends one of the host SimpleAction commands (2 desktop, 9 reboot, 10 lock,
     * 12 shutdown, 13 task manager) on the CONTROL channel as a binary Main message.
     */
    fun sendSystemAction(action: Int, reason: String = "ui"): Boolean {
        if (viewOnly) return false
        if (action !in SYSTEM_ACTIONS) return false
        val currentRtc = rtc ?: return false
        val sent = currentRtc.sendBinary(
            UuRtcClient.CONTROL_CHANNEL,
            FileTransferCodec.encodeAction(
                seq = protocolSequence++,
                timestamp = System.currentTimeMillis(),
                action = action,
            ),
        )
        OpsTrace.record("system_action", "action=$action;$reason;sent=$sent")
        return sent
    }

    /**
     * Schedules host shutdown after [minutes] while this session remains connected.
     * Passing 0 cancels a pending countdown. Not persisted across disconnects.
     */
    fun scheduleShutdown(minutes: Int): Boolean {
        shutdownTimerJob?.cancel()
        shutdownTimerJob = null
        if (minutes <= 0) {
            shutdownScheduledMinutes = 0
            shutdownDeadlineAt = 0L
            return true
        }
        if (viewOnly || rtc == null) return false
        val clamped = minutes.coerceIn(1, 24 * 60)
        val delayMs = clamped * 60_000L
        shutdownScheduledMinutes = clamped
        shutdownDeadlineAt = System.currentTimeMillis() + delayMs
        val run = generation
        shutdownTimerJob = scope.launch {
            delay(delayMs)
            if (run == generation && rtc != null) {
                val sent = sendSystemAction(12, "scheduled_shutdown")
                OpsTrace.record("scheduled_shutdown", "minutes=$clamped;sent=$sent")
            }
            shutdownScheduledMinutes = 0
            shutdownDeadlineAt = 0L
            shutdownTimerJob = null
        }
        return true
    }

    private fun resetHostActions() {
        shutdownTimerJob?.cancel()
        shutdownTimerJob = null
        shutdownScheduledMinutes = 0
        shutdownDeadlineAt = 0L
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
        runOnMain {
            resetSuperScreenState()
            resetPrivacyState()
            resetHostActions()
            abortTransferQueue("连接中断", TransferHistoryStatus.FAILED)
        }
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
        val SYSTEM_ACTIONS = setOf(2, 9, 10, 12, 13)
        const val FRAME_MS = 16L
        const val KEEPALIVE_MS = 500L
        const val DISCONNECT_GRACE_MS = 5000L
        const val MAX_RECONNECT = 3
        const val HANDSHAKE_ATTEMPTS = 12
        const val CAPTURE_STALL_MS = 1800L
        const val CAPTURE_RESTART_COOLDOWN_MS = 6000L
    }
}

private data class PendingClipboardPayload(
    val format: Int,
    val blockKey: String,
    var blockCount: Int? = null,
    val parts: java.util.TreeMap<Int, ByteArray> = java.util.TreeMap(),
    var bytes: Int = 0,
)

private data class ClipboardFileSenderState(
    val entries: List<ClipboardFileEntry>,
    val uris: List<Uri>,
    var taskId: Int? = null,
)

private data class ClipboardFileReceiverState(
    val taskId: Int,
    val autoSave: Boolean,
    val listRequestId: Long,
    val destination: File,
    val staging: File,
    var segmentCount: Int? = null,
    val segments: java.util.TreeMap<Int, List<ClipboardFileEntry>> = java.util.TreeMap(),
    var entries: List<ClipboardFileEntry> = emptyList(),
    var index: Int = 0,
    var offset: Long = 0L,
    var output: java.io.FileOutputStream? = null,
    var pendingContentsRequestId: Long? = null,
    var pendingRequestedLen: Int = 0,
    var savedCount: Int = 0,
    var doneBytes: Long = 0L,
    var totalBytes: Long = 0L,
)
