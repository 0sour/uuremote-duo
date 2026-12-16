package com.sour.duoremote

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Rational
import android.view.Choreographer
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.localVideoRotation
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.data.MemberTier
import com.sour.duoremote.data.SecureStore
import com.sour.duoremote.data.SettingsStore
import com.sour.duoremote.protocol.api.ErrorText
import com.sour.duoremote.R
import com.sour.duoremote.protocol.api.UuApiClient
import com.sour.duoremote.protocol.file.FileEntry
import com.sour.duoremote.protocol.proto.ConnectOptions
import com.sour.duoremote.protocol.rtc.RtcRuntime
import com.sour.duoremote.protocol.signaling.StreamerCapability
import com.sour.duoremote.session.ActiveTransfer
import com.sour.duoremote.session.DownloadSource
import com.sour.duoremote.session.DownloadTarget
import com.sour.duoremote.session.FileTransferState
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.session.StreamStats
import com.sour.duoremote.session.OpsTrace
import com.sour.duoremote.session.SessionStage
import com.sour.duoremote.session.QueueTaskStatus
import com.sour.duoremote.session.TransferDirection
import com.sour.duoremote.session.TransferHistoryItem
import com.sour.duoremote.session.TransferHistoryStatus
import com.sour.duoremote.session.TransferItemType
import com.sour.duoremote.session.TransferKind
import com.sour.duoremote.session.TransferStatus
import com.sour.duoremote.session.TransferTask
import com.sour.duoremote.session.UploadSource
import com.sour.duoremote.ui.AppRoute
import com.sour.duoremote.ui.components.GamepadHelpOverlay
import com.sour.duoremote.ui.devices.DeviceManageAction
import com.sour.duoremote.ui.devices.DeviceManageScreen
import com.sour.duoremote.ui.devices.DeviceManageUiState
import com.sour.duoremote.ui.files.FileTransferFlowScreen
import com.sour.duoremote.ui.files.FileTransferTopOverview
import com.sour.duoremote.ui.files.FilesDetailAction
import com.sour.duoremote.ui.files.FilesHistoryFilter
import com.sour.duoremote.ui.files.FilesQueueTab
import com.sour.duoremote.ui.files.FilesRailItem
import com.sour.duoremote.ui.files.FilesRegion
import com.sour.duoremote.ui.files.FilesScreenPage
import com.sour.duoremote.ui.files.FilesTab
import com.sour.duoremote.ui.files.FilesUiState
import com.sour.duoremote.ui.files.filesDetailActions
import com.sour.duoremote.ui.files.filesRailItems
import com.sour.duoremote.ui.files.LocalEntry
import com.sour.duoremote.ui.files.LocalFileAccess
import com.sour.duoremote.ui.files.LocalFilesUiState
import com.sour.duoremote.ui.files.LocalLocation
import com.sour.duoremote.ui.files.LocalPickerMode
import com.sour.duoremote.ui.files.LocalPickerRegion
import com.sour.duoremote.ui.files.LocalVolume
import com.sour.duoremote.ui.files.LocalVolumeKind
import com.sour.duoremote.ui.files.PendingDownload
import com.sour.duoremote.ui.files.normalizeRemotePath
import com.sour.duoremote.ui.files.pathLeafName
import com.sour.duoremote.ui.home.BlackHost
import com.sour.duoremote.ui.home.DemoDevice
import com.sour.duoremote.ui.home.DemoDevices
import com.sour.duoremote.ui.home.DeviceSort
import com.sour.duoremote.ui.home.sortDevices
import com.sour.duoremote.ui.home.EmptyDevice
import com.sour.duoremote.ui.home.HomeFocus
import com.sour.duoremote.ui.home.HomeUiState
import com.sour.duoremote.ui.host.DuoPresentation
import com.sour.duoremote.ui.host.HostCoordinator
import com.sour.duoremote.ui.host.HostLayout
import com.sour.duoremote.ui.host.ScreenMode
import com.sour.duoremote.ui.host.SingleHost
import com.sour.duoremote.ui.input.GamepadMapper
import com.sour.duoremote.ui.input.InputRouter
import com.sour.duoremote.ui.screens.keysetup.KeySetupScreen
import com.sour.duoremote.ui.screens.login.LoginBottomPane
import com.sour.duoremote.ui.screens.login.LoginController
import com.sour.duoremote.ui.screens.login.LoginMode
import com.sour.duoremote.ui.screens.login.LoginSingleScreen
import com.sour.duoremote.ui.screens.login.LoginTopPane
import com.sour.duoremote.ui.settings.SettingsCategory
import com.sour.duoremote.ui.settings.SettingsUiState
import com.sour.duoremote.ui.settings.settingsRows
import com.sour.duoremote.ui.shell.DeviceManageOverlay
import com.sour.duoremote.ui.shell.DuoAccountPage
import com.sour.duoremote.ui.shell.DuoAction
import com.sour.duoremote.ui.shell.DuoConfirmPanel
import com.sour.duoremote.ui.shell.DuoDestination
import com.sour.duoremote.ui.shell.DuoDevicesPage
import com.sour.duoremote.ui.shell.DuoKeyHint
import com.sour.duoremote.ui.shell.DuoModeTone
import com.sour.duoremote.ui.shell.DuoOverlay
import com.sour.duoremote.ui.shell.DuoSettingsPage
import com.sour.duoremote.ui.shell.DuoSettingsTop
import com.sour.duoremote.ui.shell.DuoTextButton
import com.sour.duoremote.ui.shell.DuoTopScreen
import com.sour.duoremote.ui.shell.LumaDuoShell
import com.sour.duoremote.ui.shell.rememberOverlayInitialFocus
import com.sour.duoremote.ui.luma.DuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.LumaType
import android.widget.Toast
import com.sour.duoremote.ui.streaming.DualStreamingBottom
import com.sour.duoremote.ui.streaming.KbMode
import com.sour.duoremote.ui.streaming.LocalMenuDrawer
import com.sour.duoremote.ui.streaming.RemoteVideo
import com.sour.duoremote.ui.streaming.ScreenInputMode
import com.sour.duoremote.ui.streaming.SingleStreamingScreen
import com.sour.duoremote.ui.streaming.StreamToolkit
import com.sour.duoremote.ui.streaming.StreamingUiState
import com.sour.duoremote.ui.streaming.StreamingVideoTop
import com.sour.duoremote.ui.streaming.ToolTab
import com.sour.duoremote.ui.streaming.releaseKeyboardModifiers
import com.sour.duoremote.ui.update.UpdateOverlay
import com.sour.duoremote.ui.update.UpdateUiState
import com.sour.duoremote.ui.update.UpdateViewModel
import com.sour.duoremote.ui.theme.DuoRemoteTheme
import com.sour.duoremote.ui.theme.LocalDuoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private enum class Stage { KEY_SETUP, LOGIN, HOME }

    private val host = HostCoordinator()
    private val inputRouter = InputRouter()
    private val streamingUi = StreamingUiState()
    private val homeUi = HomeUiState()
    private val settingsUi = SettingsUiState()
    private val filesUi = FilesUiState()
    private val updateViewModel: UpdateViewModel by viewModels()
    private var updateOverlayOpen by mutableStateOf(false)
    private var autoUpdateChecked = false

    private val systemImeActive: Boolean
        get() = streamingUi.tab == ToolTab.INPUT && streamingUi.kbMode == KbMode.SYSTEM
    private val localFilesUi = LocalFilesUiState()
    private var lastDownloadOpenUri: String? = null
    private var lastDownloadOpenMime: String? = null
    private var lastDownloadWasFolder = false
    private val deviceManage = DeviceManageUiState()
    private var deviceManageOpen by mutableStateOf(false)
    /** Device id waiting for a session so the file page can open automatically. */
    private var pendingFilesDeviceId by mutableStateOf<String?>(null)
    /** True while the session was opened only for the file page; closing it disconnects. */
    private var fileOnlySession = false
    private val selectedId = mutableStateOf("")
    private var duoSettings by mutableStateOf(DuoSettings())

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { onStoragePermissionResult() }

    private lateinit var secure: SecureStore
    private lateinit var settingsStore: SettingsStore
    private var hasKey by mutableStateOf(false)
    private var hasToken by mutableStateOf(false)
    private val shellPreview by lazy {
        BuildConfig.DEBUG && intent.getBooleanExtra("shell_preview", false)
    }
    private val menuPreview by lazy {
        BuildConfig.DEBUG && shellPreview &&
            intent.getStringExtra("shell_preview_screen") == "menu"
    }
    private val filesTopPreview by lazy {
        BuildConfig.DEBUG && shellPreview &&
            intent.getStringExtra("shell_preview_screen") == "files-top"
    }
    private val filesPreview by lazy {
        BuildConfig.DEBUG && shellPreview &&
            intent.getStringExtra("shell_preview_screen") == "files"
    }
    private val streamPreview by lazy {
        BuildConfig.DEBUG && shellPreview &&
            intent.getStringExtra("shell_preview_screen") == "stream"
    }
    /** Debug-only harness: logged-in shell on Settings → About with the update overlay. */
    private val updateTestPreview by lazy {
        BuildConfig.DEBUG && intent.getBooleanExtra("update_test", false)
    }
    private var api by mutableStateOf<UuApiClient?>(null)
    private var loginController by mutableStateOf<LoginController?>(null)
    private var sessionController by mutableStateOf<SessionController?>(null)
    private var activeDeviceId by mutableStateOf<String?>(null)
    private var activeDeviceName by mutableStateOf<String?>(null)
    private var route by mutableStateOf<AppRoute>(AppRoute.Home)
    private var settingsReturnRoute by mutableStateOf<AppRoute>(AppRoute.Home)
    private var filesReturnRoute by mutableStateOf<AppRoute>(AppRoute.Home)
    private var showHelp by mutableStateOf(false)
    private var pipMode by mutableStateOf(false)
    private var accountName by mutableStateOf("本机账号")
    private var memberState by mutableStateOf(MemberState())
    private var settingsTop by mutableStateOf(
        DuoSettingsTop("画面", "画质、帧率与缩放", emptyList()),
    )
    private var shellNotice by mutableStateOf<String?>(null)
    private var vipRecovered by mutableStateOf(false)
    private var sessionExpired by mutableStateOf(false)
    private var lastShellConfirmAt = 0L
    private var shellStickDirection = 0
    private var shellStickRepeat: Runnable? = null
    private val shellStickHandler = Handler(Looper.getMainLooper())
    private var accountIndex by mutableStateOf(0)
    private var accountConfirmLogout by mutableStateOf(false)
    private var devices by mutableStateOf<List<DemoDevice>>(emptyList())
    private var deviceError by mutableStateOf<String?>(null)
    private var devicesLoading by mutableStateOf(false)
    private var homeInitialFocusApplied = false

    /**
     * Debug builds compose the bottom shell slowly (~200ms), which used to share the main
     * thread with the top screen's first frame. The cover hides that gap in debug. Release
     * composes the shell in a few dozen milliseconds, so it shows the real UI immediately
     * instead of flashing a cover.
     */
    private var bootCover by mutableStateOf(BuildConfig.DEBUG)

    private lateinit var displayManager: DisplayManager
    private var presentation: DuoPresentation? = null

    /** Streaming always forwards the physical gamepad to the host; no local handling. */
    private val effectiveGamepadPassthrough: Boolean
        get() = !duoSettings.viewOnly

    private val gamepadEmulationActive: Boolean
        get() = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplays()

        override fun onDisplayRemoved(displayId: Int) = refreshDisplays()

        override fun onDisplayChanged(displayId: Int) = refreshDisplays()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        secure = SecureStore(this)
        settingsStore = SettingsStore(this)
        hasKey = secure.hasSigningKey()
        // Plain presence flag; opening EncryptedSharedPreferences here delayed the first frame.
        hasToken = secure.hasToken()
        if (shellPreview || updateTestPreview) {
            // Debug-only visual harness: no account, key, or network request is involved.
            hasKey = true
            hasToken = true
            accountName = "预览账号"
            memberState = MemberState(
                tier = when (intent.getStringExtra("shell_preview_tier")) {
                    "free" -> MemberTier.FREE
                    "svip" -> MemberTier.SVIP
                    else -> MemberTier.VIP
                },
                known = true,
            )
            devices = DemoDevices
            selectedId.value = DemoDevices.first().id
            if (updateTestPreview) {
                route = AppRoute.Settings
                settingsUi.open(SettingsCategory.ABOUT)
            }
        }

        lifecycleScope.launch {
            settingsStore.settings.collect { saved ->
                duoSettings = saved
                if (devices.isNotEmpty()) {
                    devices = sortDevices(
                        devices,
                        DeviceSort.fromStorage(saved.deviceSort),
                        saved.recentDeviceIds,
                    )
                }
                host.screenMode = saved.screenMode
                host.singleHost = saved.singleHost
                inputRouter.style = saved.gamepadStyle
                sessionController?.configure(
                    gamepadPassthrough = saved.gamepadPassthrough,
                    gamepadVibration = saved.vibration,
                    autoReconnect = saved.autoReconnect,
                    clipboardSync = saved.clipboardSync,
                    gamepadDeadzone = saved.gamepadDeadzone,
                    invertLeftY = saved.invertLeftY,
                    invertRightY = saved.invertRightY,
                    viewOnly = saved.viewOnly,
                    gamepadEmulation = saved.gamepadEmulation,
                    audioPlayback = saved.audio && !streamingUi.muted,
                    lockOnDisconnect = saved.lockOnDisconnect,
                    codec = saved.codec,
                    trueColor = saved.trueColor,
                    hdr = saved.hdr,
                )
                if (!autoUpdateChecked) {
                    autoUpdateChecked = true
                    updateViewModel.autoCheckIfEnabled(saved.autoCheckUpdate)
                }
            }
        }

        displayManager = getSystemService(DisplayManager::class.java)
        refreshDisplays()
        displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        // Compose BackHandlers in the active page win first; this callback covers read-only top
        // panes (account/login/top detail) and the bottom Presentation's fallback path.
        onBackPressedDispatcher.addCallback(this) {
            handleSystemBack()
        }

        setContent {
            DuoRemoteTheme(
                theme = duoSettings.theme,
                focusRingStyle = duoSettings.focusRingStyle,
                hapticFeedback = duoSettings.hapticFeedback,
                soundFeedback = duoSettings.soundFeedback,
                gamepadStyle = duoSettings.gamepadStyle,
            ) {
                val stage = currentStage()
                val layout = host.layout
                val updateInfo by updateViewModel.available.collectAsState()
                LaunchedEffect(updateTestPreview, updateInfo?.versionCode) {
                    if (updateTestPreview && updateInfo != null) {
                        updateOverlayOpen = true
                    }
                }
                LaunchedEffect(updateInfo?.versionName) {
                    val version = updateInfo?.versionName ?: return@LaunchedEffect
                    if (!updateOverlayOpen) {
                        shellNotice = "发现新版本 v$version · 设置 → 关于可更新"
                    }
                }

                val videoActive = sessionController?.videoTrack != null
                DisposableEffect(videoActive) {
                    if (!videoActive) {
                        onDispose { }
                    } else {
                        val choreographer = Choreographer.getInstance()
                        var lastFrameNanos = 0L
                        val callback = object : Choreographer.FrameCallback {
                            override fun doFrame(frameTimeNanos: Long) {
                                if (lastFrameNanos != 0L) {
                                    val gapMs = (frameTimeNanos - lastFrameNanos) / 1_000_000
                                    if (gapMs >= 50) {
                                        OpsTrace.record("ui_gap", gapMs.toString())
                                    }
                                }
                                lastFrameNanos = frameTimeNanos
                                choreographer.postFrameCallback(this)
                            }
                        }
                        choreographer.postFrameCallback(callback)
                        onDispose { choreographer.removeFrameCallback(callback) }
                    }
                }

                // Debug only: start the bottom shell once the top's first frame is in. The
                // cover stays on screen while the shell composes, so the bottom never shows
                // a blank frame and the gap between the two panels stays small.
                LaunchedEffect(Unit) {
                    if (!bootCover) return@LaunchedEffect
                    withFrameNanos { }
                    bootCover = false
                }

                val fileEntriesSize = sessionController?.fileState?.entries?.size ?: 0
                LaunchedEffect(fileEntriesSize) {
                    filesUi.clamp(fileEntriesSize)
                }

                LaunchedEffect(
                    streamingUi.localMenu,
                    streamingUi.streamSettingsOpen,
                    streamingUi.superScreenOpen,
                    streamingUi.screenPanelOpen,
                    systemImeActive,
                    route,
                    showHelp,
                    pipMode,
                ) {
                    val suppressed = streamingUi.localMenu ||
                        streamingUi.streamSettingsOpen ||
                        streamingUi.superScreenOpen ||
                        streamingUi.screenPanelOpen ||
                        systemImeActive ||
                        route != AppRoute.Home ||
                        showHelp ||
                        pipMode
                    if (suppressed) streamingUi.dragLock = false
                    sessionController?.setInputSuppressed(suppressed)
                }

                LaunchedEffect(hasKey) {
                    if (!shellPreview && hasKey && api == null) {
                        val key = withContext(Dispatchers.IO) { secure.signingKey() }
                        if (key == null) {
                            hasKey = false
                        } else {
                            val client = UuApiClient(secure, key)
                            api = client
                            loginController?.dispose()
                            loginController = LoginController(
                                api = client,
                                scope = this@MainActivity.lifecycleScope,
                                onLoggedIn = { hasToken = true },
                            )
                        }
                    }
                }

                // syncPresentation reuses the existing window; stage/layout changes recompose
                // the content in place. The effect covers layout changes after onStart has
                // already created the panel.
                LaunchedEffect(stage, layout) {
                    syncPresentation()
                }

                LaunchedEffect(hasToken, api) {
                    val client = api
                    if (hasToken && client != null) {
                        if (sessionController == null) {
                            sessionController = SessionController(
                                context = this@MainActivity,
                                api = client,
                                scope = this@MainActivity.lifecycleScope,
                                eglContext = { RtcRuntime.eglBase.eglBaseContext },
                            ).also {
                                it.configure(
                                    gamepadPassthrough = duoSettings.gamepadPassthrough,
                                    gamepadVibration = duoSettings.vibration,
                                    autoReconnect = duoSettings.autoReconnect,
                                    clipboardSync = duoSettings.clipboardSync,
                                    gamepadDeadzone = duoSettings.gamepadDeadzone,
                                    invertLeftY = duoSettings.invertLeftY,
                                    invertRightY = duoSettings.invertRightY,
                                    viewOnly = duoSettings.viewOnly,
                                    gamepadEmulation = duoSettings.gamepadEmulation,
                                    audioPlayback = duoSettings.audio && !streamingUi.muted,
                                    lockOnDisconnect = duoSettings.lockOnDisconnect,
                                    codec = duoSettings.codec,
                                    trueColor = duoSettings.trueColor,
                                    hdr = duoSettings.hdr,
                                )
                            }
                        }
                        loadDevices()
                        loadAccountInfo(client)
                    }
                }

                LaunchedEffect(devices) {
                    if (devices.none { it.id == selectedId.value }) {
                        selectedId.value = devices.firstOrNull()?.id ?: ""
                    }
                    if (!homeInitialFocusApplied) {
                        homeUi.reset(devices.isNotEmpty())
                        homeInitialFocusApplied = true
                    } else if (devices.isEmpty()) {
                        homeUi.toActions()
                    }
                }

                LaunchedEffect(route, sessionController?.videoTrack, duoSettings.keepScreenOn) {
                    updateKeepScreenOn()
                    if (route == AppRoute.Files && sessionController?.videoTrack == null) {
                        route = AppRoute.Home
                        filesReturnRoute = AppRoute.Home
                        localFilesUi.close()
                        streamingUi.localMenu = false
                    }
                }

                // "文件传输" from device management may need to connect first. Wait for the
                // FTP handshake rather than a video track: file-only sessions never request
                // capture, so no video track arrives and the host stays usable.
                LaunchedEffect(
                    sessionController?.videoTrack,
                    sessionController?.protocolReady,
                    sessionController?.stage,
                    pendingFilesDeviceId,
                ) {
                    val target = pendingFilesDeviceId ?: return@LaunchedEffect
                    val client = sessionController
                    if (client?.protocolReady == true && activeDeviceId == target) {
                        pendingFilesDeviceId = null
                        openFiles()
                        return@LaunchedEffect
                    }
                    if (activeDeviceId != null && activeDeviceId != target) {
                        pendingFilesDeviceId = null
                        return@LaunchedEffect
                    }
                    if (client?.stage == SessionStage.FAILED) {
                        pendingFilesDeviceId = null
                        fileOnlySession = false
                        val reason = client.message?.takeIf { it.isNotBlank() } ?: "连接失败"
                        shellNotice = "文件传输：$reason"
                        deviceError = "文件传输连接失败：$reason"
                    }
                }
                LaunchedEffect(pendingFilesDeviceId) {
                    val target = pendingFilesDeviceId ?: return@LaunchedEffect
                    kotlinx.coroutines.delay(30_000)
                    if (pendingFilesDeviceId == target) {
                        pendingFilesDeviceId = null
                        fileOnlySession = false
                        shellNotice = "文件传输：连接超时"
                    }
                }

                LaunchedEffect(duoSettings.viewOnly) {
                    if (duoSettings.viewOnly) {
                        sessionController?.cancelFileTransfer()
                        localFilesUi.close()
                        if (route == AppRoute.Files) closeFiles()
                        if (route == AppRoute.Devices) closeDeviceManage()
                    }
                }

                Box(Modifier.fillMaxSize()) {
                    if (streamPreview) {
                        StreamToolkitPreviewContent()
                    } else if (filesTopPreview) {
                        // Debug-only visual harness for the dual-screen top flow overview.
                        FilesTopPreviewContent()
                    } else if (filesPreview) {
                        FilesPreviewContent()
                    } else {
                        ActivityContent(stage, layout)
                    }
                    // DUAL keeps the top read-only, so help belongs to the bottom pane only.
                    if (showHelp && layout == HostLayout.SINGLE_TOP) {
                        GamepadHelpOverlay(onClose = { showHelp = false })
                    }
                    if (layout == HostLayout.SINGLE_TOP && updateOverlayOpen) {
                        UpdateOverlay(
                            viewModel = updateViewModel,
                            onClose = ::closeUpdateOverlay,
                        )
                    }
                    if (menuPreview) {
                        // Debug-only visual harness for the in-stream local menu.
                        LocalMenuDrawer(
                            deviceName = activeDeviceName ?: "DESKTOP-2GURODP",
                            connected = true,
                            onClose = {},
                            onSettings = {},
                            onFiles = {},
                            onCopyDiagnostics = {},
                            onDisconnect = {},
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ActivityContent(stage: Stage, layout: HostLayout) {
        val updateInfo by updateViewModel.available.collectAsState()
        if (pipMode) {
            val video = sessionController?.videoTrack
            val client = sessionController
            if (video != null && client != null) {
                RemoteVideo(
                    track = video,
                    modifier = Modifier.fillMaxSize(),
                    directTouch = false,
                    session = client,
                    scale = duoSettings.videoScale,
                )
            } else {
                BlackHost(modifier = Modifier.fillMaxSize())
            }
            return
        }
        when (stage) {
            Stage.KEY_SETUP -> KeySetupScreen(
                secure = secure,
                onReady = { hasKey = true },
                onExit = { finish() },
            )

            Stage.LOGIN -> {
                val controller = loginController
                when {
                    api == null || controller == null -> LoadingScreen("正在准备登录…")

                    layout == HostLayout.DUAL -> LoginTopPane(controller = controller)

                    layout == HostLayout.SINGLE_TOP -> LoginSingleScreen(
                        controller = controller,
                        onBack = ::handleLoginBack,
                    )

                    else -> BlackHost(modifier = Modifier.fillMaxSize())
                }
            }

            Stage.HOME -> {
                val homeVideo = sessionController?.videoTrack
                // Single-screen mode uses the browse shell for the three rail pages. The shell
                // stays mounted across them so only the rail highlight and the content move.
                val shell = layout == HostLayout.SINGLE_TOP && when (route) {
                    AppRoute.Home -> homeVideo == null
                    AppRoute.Settings, AppRoute.Account -> true
                    else -> false
                }
                if (shell) {
                    ShellHost()
                } else {
                    when (route) {
                AppRoute.Settings -> when (layout) {
                    HostLayout.DUAL -> DuoTopScreen(
                        destination = DuoDestination.SETTINGS,
                        device = selectedDevice(),
                        deviceCount = devices.size,
                        onlineCount = devices.count { it.online },
                        accountName = accountName,
                        member = memberState,
                        preferenceSummary = preferenceSummary(),
                        settingsTop = settingsTop,
                        sessionStatus = homeStatus(),
                        version = "v${BuildConfig.VERSION_NAME}",
                        updateVersion = updateInfo?.versionName,
                        modifier = Modifier.fillMaxSize(),
                    )

                    HostLayout.SINGLE_TOP -> SettingsPageContent()

                    HostLayout.SINGLE_BOTTOM -> BlackHost(modifier = Modifier.fillMaxSize())
                }

                AppRoute.Account -> {
                    when (layout) {
                        HostLayout.DUAL -> DuoTopScreen(
                            destination = DuoDestination.ACCOUNT,
                            device = selectedDevice(),
                            deviceCount = devices.size,
                            onlineCount = devices.count { it.online },
                            accountName = accountName,
                            member = memberState,
                            preferenceSummary = preferenceSummary(),
                            settingsTop = settingsTop,
                            sessionStatus = homeStatus(),
                            version = "v${BuildConfig.VERSION_NAME}",
                            updateVersion = updateInfo?.versionName,
                            modifier = Modifier.fillMaxSize(),
                        )

                        HostLayout.SINGLE_TOP -> AccountPageContent()

                        HostLayout.SINGLE_BOTTOM -> BlackHost(modifier = Modifier.fillMaxSize())
                    }
                }

                AppRoute.Devices -> when (layout) {
                    HostLayout.DUAL -> DuoTopScreen(
                        destination = DuoDestination.DEVICES,
                        device = selectedDevice(),
                        deviceCount = devices.size,
                        onlineCount = devices.count { it.online },
                        accountName = accountName,
                        member = memberState,
                        preferenceSummary = preferenceSummary(),
                        settingsTop = settingsTop,
                        sessionStatus = homeStatus(),
                        version = "v${BuildConfig.VERSION_NAME}",
                        updateVersion = updateInfo?.versionName,
                        modifier = Modifier.fillMaxSize(),
                    )

                    HostLayout.SINGLE_TOP -> DeviceManageRouteContent(Modifier.fillMaxSize())
                    HostLayout.SINGLE_BOTTOM -> BlackHost(modifier = Modifier.fillMaxSize())
                }

                AppRoute.Files -> {
                    val video = sessionController?.videoTrack
                    val client = sessionController
                    when {
                        video != null && client != null && layout == HostLayout.DUAL ->
                            FileTransferTopOverview(
                                filesUi = filesUi,
                                localFilesUi = localFilesUi,
                                tasks = client.transferTasks,
                                history = client.transferHistory,
                                remotePath = client.fileState.path,
                                deviceName = activeDeviceName ?: "远程设备",
                                modifier = Modifier.fillMaxSize(),
                            )

                        video != null && client != null && layout == HostLayout.SINGLE_TOP ->
                            FilesRouteContent(client, Modifier.fillMaxSize())

                        else -> BlackHost(modifier = Modifier.fillMaxSize())
                    }
                }

                AppRoute.Home -> {
                    val selected = selectedDevice() ?: EmptyDevice
                    val video = sessionController?.videoTrack
                    val client = sessionController
                    LaunchedEffect(streamingUi.screenInput, client) {
                        client?.setHostCursorCapture(true)
                    }
                    when {
                        video != null && client != null && layout == HostLayout.DUAL -> StreamingVideoTop(
                            track = video,
                            title = activeDeviceName ?: selected.name,
                            status = client.message,
                            stats = client.stats,
                            session = client,
                            onMenu = { streamingUi.localMenu = true },
                            modifier = Modifier.fillMaxSize(),
                            diagnostics = duoSettings.diagnostics,
                            directTouch = streamingUi.screenInput == ScreenInputMode.TOUCH,
                            touchpadMode = streamingUi.screenInput == ScreenInputMode.TOUCHPAD,
                            cursorVisible = false,
                            cursorShape = client.cursorShape,
                            cursor = { streamingUi.cursorX to streamingUi.cursorY },
                            onTouchpadCursor = streamingUi::moveCursorTo,
                            touchpadSensitivity = duoSettings.touchpadSensitivity,
                            onRemoteCursor = streamingUi::moveCursorTo,
                            viewOnly = duoSettings.viewOnly,
                            videoScale = duoSettings.videoScale,
                            rotationDegrees = localVideoRotation(duoSettings.screenOrientation),
                        )

                        video != null && client != null && layout == HostLayout.SINGLE_TOP -> SingleStreamingScreen(
                            track = video,
                            title = activeDeviceName ?: selected.name,
                            status = client.message,
                            stats = client.stats,
                            ui = streamingUi,
                            settings = duoSettings,
                            member = memberState,
                            session = client,
                            onOpenFiles = ::openFiles,
                            onUpdateSettings = ::updateSettings,
                            onDisconnect = ::disconnectSession,
                            onReconnect = ::reconnectSession,
                            onCopyDiagnostics = ::copyStreamDiagnostics,
                            modifier = Modifier.fillMaxSize(),
                        )

                        layout == HostLayout.DUAL -> DuoTopScreen(
                            destination = DuoDestination.DEVICES,
                            device = selected,
                            deviceCount = devices.size,
                            onlineCount = devices.count { it.online },
                            accountName = accountName,
                            member = memberState,
                            preferenceSummary = preferenceSummary(),
                            settingsTop = settingsTop,
                            sessionStatus = homeStatus(),
                            version = "v${BuildConfig.VERSION_NAME}",
                            updateVersion = updateInfo?.versionName,
                            modifier = Modifier.fillMaxSize(),
                        )

                        layout == HostLayout.SINGLE_BOTTOM -> BlackHost(modifier = Modifier.fillMaxSize())

                        else -> DevicesPageContent()
                    }
                }
                    }
                }
            }
        }
    }

    @Composable
    private fun DeviceManageRouteContent(modifier: Modifier = Modifier) {
        DeviceManageScreen(
            devices = devices,
            selectedId = selectedId.value,
            ui = deviceManage,
            onSelect = { selectedId.value = it.id },
            onRename = { beginDeviceAction(DeviceManageAction.RENAME) },
            onReboot = { beginDeviceAction(DeviceManageAction.REBOOT) },
            onRemove = { beginDeviceAction(DeviceManageAction.REMOVE) },
            onConfirm = ::confirmDeviceAction,
            onCancelAction = deviceManage::cancelAction,
            onBack = ::closeDeviceManage,
            modifier = modifier,
        )
    }

    @Composable
    private fun FilesRouteContent(client: SessionController, modifier: Modifier = Modifier) {
        FileTransferFlowScreen(
            filesUi = filesUi,
            localFilesUi = localFilesUi,
            remoteState = client.fileState,
            tasks = client.transferTasks,
            history = client.transferHistory,
            deviceName = activeDeviceName ?: "远程设备",
            onBack = ::filesFlowBack,
            onOpenQueue = {
                filesUi.screen = FilesScreenPage.QUEUE
                filesUi.queueTab = FilesQueueTab.QUEUE
            },
            onStartRemoteDownload = ::startDownloadFlow,
            onStartLocalUpload = ::startUploadFlow,
            onCancelTask = { task ->
                client.cancelTransferTask(task.id)
                filesUi.notice = "已取消 ${task.name}"
            },
            onPauseTask = { task ->
                client.pauseTransferTask(task.id)
                filesUi.notice = "已暂停 ${task.name}"
            },
            onResumeTask = { task ->
                client.resumeTransferTask(task.id)
                filesUi.notice = "已继续 ${task.name}"
            },
            onRetryHistory = { item ->
                client.retryTransferHistory(item.id)
                filesUi.screen = FilesScreenPage.QUEUE
                filesUi.queueTab = FilesQueueTab.QUEUE
                filesUi.notice = "已重新加入队列"
            },
            onDeleteHistory = { item -> client.removeTransferHistory(item.id) },
            onClearHistory = {
                client.clearTransferHistory()
                filesUi.clearHistoryConfirm = false
                filesUi.notice = "已清空历史"
            },
            onOpenHistory = ::openHistoryItem,
            onOpenRemoteFolder = ::openRemoteFlowFolder,
            onRemoteDrive = ::openRemoteFlowPath,
            onRemoteUp = ::remoteFlowUp,
            onRemoteRefresh = {
                filesUi.error = null
                filesUi.notice = null
                client.listFiles(client.fileState.path)
            },
            onOpenPathEditor = { filesUi.openPathEditor(client.fileState.path) },
            onConfirmPath = ::confirmFilePath,
            onClosePathEditor = { filesUi.closePathEditor() },
            onToggleRemotePick = { entry -> filesUi.toggleRemotePick(entry, client.fileState.path) },
            onRemoteNext = ::downloadFlowNext,
            onRemoteUploadHere = ::uploadFlowEnqueue,
            onRequestPermission = ::requestLocalPermission,
            onSelectLocalVolume = ::selectLocalRoot,
            onLocalUp = ::localFlowUp,
            onLocalRefresh = ::refreshLocal,
            onOpenLocalEntry = ::openLocalEntry,
            onLocalNext = ::uploadFlowNext,
            onLocalDownloadHere = ::downloadFlowEnqueue,
            onClearMessage = {
                filesUi.error = null
                filesUi.notice = null
            },
            modifier = modifier,
        )
    }

    @Composable
    private fun PresentationContent(stage: Stage, layout: HostLayout) {
        val video = sessionController?.videoTrack
        val client = sessionController
        when (stage) {
            Stage.LOGIN -> {
                val controller = loginController
                when {
                    controller == null -> LoadingScreen("正在准备登录…")
                    layout == HostLayout.DUAL -> LoginBottomPane(
                        controller = controller,
                        onBack = ::handleLoginBack,
                    )

                    else -> LoginSingleScreen(
                        controller = controller,
                        onBack = ::handleLoginBack,
                    )
                }
            }

            Stage.HOME -> {
                // The three rail pages share one mounted shell; only the rail highlight and
                // the content area animate, never the whole bottom page.
                val shell = when (route) {
                    AppRoute.Home -> video == null
                    AppRoute.Settings, AppRoute.Account -> true
                    else -> false
                }
                if (shell) {
                    ShellHost()
                } else {
                    when (route) {
                AppRoute.Settings -> SettingsPageContent()

                AppRoute.Account -> AccountPageContent()

                AppRoute.Files -> if (video != null && client != null) {
                    FilesRouteContent(client, Modifier.fillMaxSize())
                } else {
                    BlackHost(modifier = Modifier.fillMaxSize())
                }

                AppRoute.Devices -> DeviceManageRouteContent(Modifier.fillMaxSize())

                AppRoute.Home -> when {
                    video != null && client != null && layout == HostLayout.DUAL -> DualStreamingBottom(
                        title = activeDeviceName ?: "正在串流",
                        status = client.message,
                        stats = client.stats,
                        ui = streamingUi,
                        settings = duoSettings,
                        member = memberState,
                        session = client,
                        onOpenFiles = ::openFiles,
                        onUpdateSettings = ::updateSettings,
                        onDisconnect = ::disconnectSession,
                        onReconnect = ::reconnectSession,
                        onCopyDiagnostics = ::copyStreamDiagnostics,
                        modifier = Modifier.fillMaxSize(),
                    )

                    video != null && client != null -> SingleStreamingScreen(
                        track = video,
                        title = activeDeviceName ?: "正在串流",
                        status = client.message,
                        stats = client.stats,
                        ui = streamingUi,
                        settings = duoSettings,
                        member = memberState,
                        session = client,
                        onOpenFiles = ::openFiles,
                        onUpdateSettings = ::updateSettings,
                        onDisconnect = ::disconnectSession,
                        onReconnect = ::reconnectSession,
                        onCopyDiagnostics = ::copyStreamDiagnostics,
                        modifier = Modifier.fillMaxSize(),
                    )

                    else -> DevicesPageContent()
                }
                    }
                }
            }

            Stage.KEY_SETUP -> BlackHost(modifier = Modifier.fillMaxSize())
        }
    }

    private fun onStoragePermissionResult() {
        if (!localFilesUi.visible || !localFilesUi.permissionPrompt) return
        if (LocalFileAccess.hasAllFilesAccess(this)) {
            showLocalVolumes()
        } else {
            localFilesUi.showPermissionPrompt("未授予所有文件访问权限")
        }
    }

    private fun requestLocalPermission() {
        if (!localFilesUi.visible) return
        localFilesUi.reportError(null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appUri = Uri.parse("package:$packageName")
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, appUri)
            runCatching { startActivity(intent) }.onFailure {
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }.onFailure {
                    localFilesUi.reportError("无法打开“所有文件访问权限”设置页")
                }
            }
        } else {
            storagePermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ),
            )
        }
    }

    private fun showLocalVolumes() {
        val volumes = LocalFileAccess.volumes(this)
        localFilesUi.updateVolumes(volumes)
        if (volumes.isEmpty()) {
            localFilesUi.showPermissionPrompt("未检测到可访问的存储设备")
            return
        }
        val root = volumes.firstOrNull { it.kind == LocalVolumeKind.INTERNAL } ?: volumes.first()
        if (localFilesUi.mode == LocalPickerMode.DOWNLOAD) {
            openLocalDownloadRoot(root)
        } else {
            selectLocalRoot(root)
        }
    }

    private fun openLocalDownloadRoot(root: LocalVolume) {
        val rootLocation = LocalLocation(root.id, root.label, root.path)
        val download = java.io.File(root.path, "Download")
        if (download.isDirectory) {
            val downloadLocation = LocalLocation(root.id, "Download", download.absolutePath)
            localFilesUi.beginAt(rootLocation)
            localFilesUi.push(downloadLocation)
            loadLocal(downloadLocation)
        } else {
            selectLocalRoot(root)
        }
    }

    private fun selectLocalRoot(volume: LocalVolume) {
        val location = LocalLocation(
            volumeId = volume.id,
            label = volume.label,
            path = volume.path,
        )
        localFilesUi.beginAt(location)
        loadLocal(location)
    }

    private fun startLocalPicker(
        mode: LocalPickerMode,
        remoteDir: String,
        pending: List<PendingDownload>,
    ) {
        localFilesUi.open(mode = mode, remoteDir = remoteDir, pending = pending)
        if (LocalFileAccess.hasAllFilesAccess(this)) {
            showLocalVolumes()
        } else {
            localFilesUi.showPermissionPrompt()
        }
    }

    private fun loadLocal(location: LocalLocation) {
        val token = localFilesUi.loadToken
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { LocalFileAccess.list(this@MainActivity, location) }
            }
            result.onSuccess { entries ->
                localFilesUi.loaded(token, location, entries)
            }.onFailure { error ->
                localFilesUi.failed(
                    token,
                    "无法读取文件夹：${error.message ?: "权限或存储不可用"}",
                )
            }
        }
    }

    private fun openLocalEntry(entry: LocalEntry) {
        if (!entry.isDirectory) return
        val current = localFilesUi.current ?: return
        val next = LocalLocation(
            volumeId = current.volumeId,
            label = entry.name,
            path = entry.path,
        )
        localFilesUi.push(next)
        loadLocal(next)
    }

    private fun localBack() {
        if (!localFilesUi.visible) return
        if (localFilesUi.permissionPrompt) {
            localFilesUi.close()
            return
        }
        val target = localFilesUi.pop()
        if (target == null) {
            localFilesUi.close()
        } else {
            loadLocal(target)
        }
    }

    private fun refreshLocal() {
        if (!localFilesUi.visible || localFilesUi.permissionPrompt) return
        if (!LocalFileAccess.hasAllFilesAccess(this)) {
            localFilesUi.showPermissionPrompt("所有文件访问权限已被收回")
            return
        }
        val volumes = LocalFileAccess.volumes(this)
        localFilesUi.updateVolumes(volumes)
        val current = localFilesUi.current
        if (current == null || volumes.none { it.id == current.volumeId }) {
            showLocalVolumes()
            return
        }
        localFilesUi.retry()
        loadLocal(current)
    }

    private fun openLocalUpload() {
        val client = sessionController ?: return
        if (duoSettings.viewOnly) return
        filesUi.error = null
        filesUi.notice = null
        startLocalPicker(
            mode = LocalPickerMode.UPLOAD,
            remoteDir = client.fileState.path,
            pending = emptyList(),
        )
    }

    private fun openLocalDownload(entries: List<FileEntry>) {
        val client = sessionController ?: return
        if (duoSettings.viewOnly) return
        val files = entries.filterNot { it.isDirectory }
        if (files.isEmpty()) {
            filesUi.error = "请选择文件"
            return
        }
        val pending = files.map { entry ->
            PendingDownload(
                name = entry.name,
                remotePath = entry.fullPath.ifBlank {
                    FileTransferState.childOf(client.fileState.path, entry.name)
                },
                size = entry.size,
            )
        }
        filesUi.error = null
        filesUi.notice = null
        startLocalPicker(
            mode = LocalPickerMode.DOWNLOAD,
            remoteDir = client.fileState.path,
            pending = pending,
        )
        filesUi.clearMarked()
    }

    private fun openLocalFolderDownload(entry: FileEntry) {
        val client = sessionController ?: return
        if (duoSettings.viewOnly) return
        if (!entry.isDirectory) {
            openLocalDownload(listOf(entry))
            return
        }
        val remotePath = entry.fullPath.ifBlank {
            FileTransferState.childOf(client.fileState.path, entry.name)
        }
        filesUi.error = null
        filesUi.notice = null
        startLocalPicker(
            mode = LocalPickerMode.DOWNLOAD,
            remoteDir = client.fileState.path,
            pending = listOf(
                PendingDownload(
                    name = entry.name,
                    remotePath = remotePath,
                    size = -1L,
                    isFolder = true,
                ),
            ),
        )
        filesUi.clearMarked()
    }

    private fun confirmLocalPicker() {
        when (localFilesUi.mode) {
            LocalPickerMode.UPLOAD -> confirmLocalUpload()
            LocalPickerMode.DOWNLOAD -> confirmLocalDownload()
        }
    }

    /**
     * Uploads one local folder tree: create the remote directory structure first, then queue
     * every file into its matching remote directory. The local scan runs off the main thread.
     */
    private fun uploadLocalFolder(entry: LocalEntry) {
        val client = sessionController
        if (client == null || duoSettings.viewOnly) {
            localFilesUi.reportError("会话未连接")
            return
        }
        if (!entry.isDirectory) {
            localFilesUi.reportError("请选择一个文件夹")
            return
        }
        val location = localFilesUi.current
        if (location == null) {
            localFilesUi.reportError("无法读取当前文件夹")
            return
        }
        val remoteParent = localFilesUi.remoteDir.ifBlank { client.fileState.path }
        if (remoteParent.isBlank()) {
            localFilesUi.reportError("远端目录无效")
            return
        }
        localFilesUi.reportError(null)
        localFilesUi.note("正在扫描文件夹…")
        lifecycleScope.launch {
            val tree = withContext(Dispatchers.IO) {
                LocalFileAccess.collectTree(entry)
            }
            if (tree == null) {
                localFilesUi.reportError("无法读取文件夹，或文件数量超过 5000")
                return@launch
            }
            if (tree.files.isEmpty() && tree.folders.isEmpty()) {
                localFilesUi.reportError("文件夹为空")
                return@launch
            }
            val remoteRoot = remoteJoin(remoteParent, entry.name)
            val folders = buildList {
                add(remoteRoot)
                tree.folders.forEach { add(remoteJoin(remoteRoot, it)) }
            }
            localFilesUi.close()
            filesUi.error = null
            filesUi.notice = null
            filesUi.tab = FilesTab.QUEUE
            val prepared = client.prepareRemoteFolders(folders) { ok, message ->
                if (!ok) {
                    filesUi.error = message ?: "无法创建远端文件夹"
                    return@prepareRemoteFolders
                }
                if (tree.files.isEmpty()) {
                    filesUi.notice = "已创建远端空文件夹 ${entry.name}"
                    return@prepareRemoteFolders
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
                            remoteJoin(remoteRoot, parent)
                        },
                    )
                }
                if (!client.uploadFiles(sources, remoteRoot)) {
                    filesUi.error = client.fileState.error ?: "无法开始上传"
                }
            }
            if (!prepared) filesUi.error = client.fileState.error ?: "无法创建远端文件夹"
        }
    }

    private fun remoteJoin(parent: String, child: String): String {
        val base = parent.trimEnd('\\', '/')
        val sep = if ('\\' in parent || parent.contains(':')) '\\' else if ('/' in parent) '/' else '\\'
        val relative = child.trim()
            .replace('\\', sep)
            .replace('/', sep)
            .trimStart(sep)
        return if (base.isEmpty()) relative else "$base$sep$relative"
    }

    private fun confirmLocalUpload() {
        val client = sessionController
        if (client == null || duoSettings.viewOnly) {
            localFilesUi.reportError("会话未连接")
            return
        }
        lastDownloadOpenUri = null
        lastDownloadOpenMime = null
        lastDownloadWasFolder = false
        val marked = localFilesUi.markedEntries
        val selected = localFilesUi.selected
        val entries = if (marked.isNotEmpty()) marked else listOfNotNull(selected)
        if (entries.isEmpty() || entries.any { it.isDirectory }) {
            localFilesUi.reportError("请选择文件")
            return
        }
        val sources = ArrayList<UploadSource>(entries.size)
        for (entry in entries) {
            val size = LocalFileAccess.sizeOf(this, entry)
            if (size < 0L) {
                localFilesUi.reportError("无法读取 ${entry.name} 的大小")
                return
            }
            sources += UploadSource(
                name = entry.name,
                size = size,
                modifiedTime = entry.modifiedTime,
                open = { LocalFileAccess.openInput(this@MainActivity, entry) },
            )
        }
        val remoteDir = localFilesUi.remoteDir
        localFilesUi.close()
        filesUi.error = null
        filesUi.tab = FilesTab.QUEUE
        val started = client.uploadFiles(sources, remoteDir)
        if (!started) filesUi.error = client.fileState.error ?: "无法开始上传"
    }

    private fun confirmLocalDownload() {
        val client = sessionController
        if (client == null || duoSettings.viewOnly) {
            localFilesUi.reportError("会话未连接")
            return
        }
        val pending = localFilesUi.pendingDownloads
        if (pending.isEmpty()) {
            localFilesUi.reportError("没有待下载文件")
            return
        }
        val location = localFilesUi.current
        if (location == null) {
            localFilesUi.reportError("请选择保存文件夹")
            return
        }
        val folder = pending.singleOrNull()?.takeIf { it.isFolder }
        if (folder != null) {
            lastDownloadOpenUri = null
            lastDownloadOpenMime = null
            lastDownloadWasFolder = true
            val writer = LocalFileAccess.createFolderWriter(this, location, folder.name)
            if (writer == null) {
                localFilesUi.reportError("无法创建目标文件夹")
                return
            }
            localFilesUi.close()
            filesUi.error = null
            filesUi.tab = FilesTab.QUEUE
            val started = client.downloadFolder(
                folderPath = folder.remotePath,
                folderName = folder.name,
            ) { _, info ->
                writer.open(info.relPath)?.stream
            }
            if (!started) {
                writer.deleteRoot()
                filesUi.error = client.fileState.error ?: "无法开始下载文件夹"
            }
            return
        }
        val sources = pending.map { item ->
            DownloadSource(
                remotePath = item.remotePath,
                name = item.name,
                size = item.size,
                openOutput = {
                    LocalFileAccess.createOutput(this, location, item.name)?.let { output ->
                        lastDownloadOpenUri = output.openUri
                        lastDownloadOpenMime = output.mime
                        lastDownloadWasFolder = false
                        DownloadTarget(
                            stream = output.stream,
                            abort = output.delete,
                        )
                    }
                },
            )
        }
        localFilesUi.close()
        filesUi.error = null
        filesUi.tab = FilesTab.QUEUE
        val started = client.downloadFiles(sources)
        if (!started) filesUi.error = client.fileState.error ?: "无法开始下载"
    }

    private fun openTransferRecord() {
        val client = sessionController ?: return
        val transfer = client.fileState.transfer ?: return
        filesUi.error = null
        when {
            transfer.status != TransferStatus.COMPLETED -> {
                filesUi.error = "传输尚未完成"
                return
            }

            transfer.kind != TransferKind.DOWNLOAD -> {
                filesUi.error = "上传记录没有本地文件"
                return
            }

            lastDownloadWasFolder -> {
                filesUi.error = "文件夹已保存到所选位置"
                return
            }

            lastDownloadOpenUri == null -> {
                filesUi.error = "无法生成文件打开地址"
                return
            }
        }
        val openUri = lastDownloadOpenUri ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(
                Uri.parse(openUri),
                lastDownloadOpenMime ?: "application/octet-stream",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val options = ActivityOptions.makeBasic()
        presentation?.display?.let { options.setLaunchDisplayId(it.displayId) }
        runCatching { startActivity(intent, options.toBundle()) }
            .onFailure { filesUi.error = "没有可打开此文件的应用" }
    }

    private fun deleteTransferRecord() {
        val client = sessionController ?: return
        val transfer = client.fileState.transfer ?: return
        val active = transfer.status == TransferStatus.PREPARING ||
            transfer.status == TransferStatus.TRANSFERRING ||
            transfer.status == TransferStatus.WAITING
        if (active) client.cancelFileTransfer()
        client.clearFileTransferRecord()
        lastDownloadOpenUri = null
        lastDownloadOpenMime = null
        lastDownloadWasFolder = false
        filesUi.queueIndex = 0
    }

    private fun rememberRecentDevice(id: String) {
        val recent = (listOf(id) + duoSettings.recentDeviceIds.split(','))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(8)
            .joinToString(",")
        if (recent != duoSettings.recentDeviceIds) {
            updateSettings(duoSettings.copy(recentDeviceIds = recent))
        }
    }

    private fun connectSession(device: DemoDevice) {
        rememberRecentDevice(device.id)
        activeDeviceId = device.id
        activeDeviceName = device.name
        fileOnlySession = false
        pendingFilesDeviceId = null
        route = AppRoute.Home
        showHelp = false
        streamingUi.resetForNewSession()
        val effective = memberState.effective(duoSettings)
        sessionController?.connect(
            device.id,
            effective.toConnectOptions(),
            effective.toStreamerData(),
        )
    }

    /**
     * File transfer must not request desktop capture: the host would engage its privacy screen
     * and block the local user. CT_FILETRANSFER keeps the data channels while capture stays off.
     */
    private fun connectForFiles(device: DemoDevice) {
        rememberRecentDevice(device.id)
        activeDeviceId = device.id
        activeDeviceName = device.name
        fileOnlySession = true
        pendingFilesDeviceId = device.id
        shellNotice = "正在连接 ${device.name}…"
        route = AppRoute.Home
        showHelp = false
        streamingUi.resetForNewSession()
        val effective = memberState.effective(duoSettings)
        sessionController?.connect(
            device.id,
            effective.toConnectOptions(fileTransfer = true),
            effective.toStreamerData(),
        )
    }

    private fun disconnectSession() {
        sessionController?.disconnect()
        activeDeviceId = null
        activeDeviceName = null
        fileOnlySession = false
        pendingFilesDeviceId = null
        route = AppRoute.Home
        settingsReturnRoute = AppRoute.Home
        filesReturnRoute = AppRoute.Home
        filesUi.reset()
        localFilesUi.close()
        showHelp = false
        streamingUi.resetForNewSession()
    }

    private fun reconnectSession() {
        val id = activeDeviceId ?: return
        val effective = memberState.effective(duoSettings)
        sessionController?.connect(
            id,
            effective.toConnectOptions(fileTransfer = fileOnlySession),
            effective.toStreamerData(),
        )
    }

    private fun openSettings(initial: SettingsCategory = settingsUi.category) {
        streamingUi.localMenu = false
        settingsReturnRoute = when (route) {
            AppRoute.Account -> AppRoute.Account
            else -> AppRoute.Home
        }
        settingsUi.open(initial)
        route = AppRoute.Settings
    }

    private fun openPreferences() {
        openSettings(SettingsCategory.PICTURE)
    }

    private fun closeSettings() {
        settingsUi.confirmReset = false
        route = settingsReturnRoute
        settingsReturnRoute = AppRoute.Home
    }

    private fun openDeviceManage() {
        if (duoSettings.viewOnly) {
            deviceError = "仅观看模式下不能管理设备"
            return
        }
        val index = devices.indexOfFirst { it.id == selectedId.value }
        deviceManage.reset()
        if (index >= 0) deviceManage.select(index)
        deviceManageOpen = true
    }

    private fun closeDeviceManage() {
        deviceManage.reset()
        deviceManageOpen = false
    }

    private fun handleDevicesKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_UP) return false
        val code = event.keyCode
        val action = deviceManage.action
        if (action != null) {
            if (action == DeviceManageAction.RENAME) {
                return when (code) {
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BACK -> {
                        deviceManage.cancelAction()
                        true
                    }

                    else -> false
                }
            }
            return when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP -> {
                    deviceManage.moveConfirm(-1)
                    true
                }

                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    deviceManage.moveConfirm(1)
                    true
                }

                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                -> {
                    if (deviceManage.confirmIndex == 0) confirmDeviceAction()
                    else deviceManage.cancelAction()
                    true
                }

                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BACK -> {
                    deviceManage.cancelAction()
                    true
                }

                else -> false
            }
        }
        if (deviceManage.searching) {
            return when (code) {
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BACK -> {
                    deviceManage.stopSearch()
                    true
                }

                else -> false
            }
        }
        return when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                deviceManage.moveIndex(-1, deviceManage.filtered(devices).size)
                true
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                deviceManage.moveIndex(1, deviceManage.filtered(devices).size)
                true
            }

            KeyEvent.KEYCODE_BUTTON_L2 -> {
                deviceManage.startSearch()
                true
            }

            // Secondary hint (top button) is ButtonY, action hint (left) is ButtonX.
            KeyEvent.KEYCODE_BUTTON_Y -> {
                beginDeviceAction(DeviceManageAction.RENAME)
                true
            }

            KeyEvent.KEYCODE_BUTTON_X -> {
                beginDeviceAction(DeviceManageAction.REBOOT)
                true
            }

            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                beginDeviceAction(DeviceManageAction.REMOVE)
                true
            }

            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            -> {
                beginDeviceAction(DeviceManageAction.RENAME)
                true
            }

            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BACK -> {
                closeDeviceManage()
                true
            }

            else -> false
        }
    }

    private fun beginDeviceAction(action: DeviceManageAction) {
        val device = deviceManage.selectedDevice(devices)
        if (device == null) {
            deviceManage.error = "请选择一个设备"
            return
        }
        when (action) {
            DeviceManageAction.RENAME -> deviceManage.begin(action, device.name)
            DeviceManageAction.REBOOT -> {
                if (device.online) deviceManage.begin(action, device.name)
                else deviceManage.error = "设备已离线，无法重启"
            }

            DeviceManageAction.REMOVE -> {
                if (!device.online) deviceManage.begin(action, device.name)
                else deviceManage.error = "在线设备不能移除，请先在该设备退出登录"
            }
        }
    }

    private fun confirmDeviceAction() {
        val device = deviceManage.selectedDevice(devices) ?: return
        val action = deviceManage.action ?: return
        if (deviceManage.busy) return
        when (action) {
            DeviceManageAction.RENAME -> {
                val name = deviceManage.draftName.trim()
                if (name.isEmpty() || name.length > 40) {
                    deviceManage.error = "设备名称须为 1–40 个字符"
                    return
                }
                runDeviceAction(
                    success = "已重命名为 $name",
                    block = { it.renameDevice(device.id, name) },
                )
            }

            DeviceManageAction.REBOOT -> runDeviceAction(
                success = "已发送重启请求",
                block = { it.rebootDevice(device.id) },
            )

            DeviceManageAction.REMOVE -> runDeviceAction(
                success = "已从账号移除 ${device.name}",
                block = { it.unbindDevice(device.id, device.shared) },
            )
        }
    }

    private fun runDeviceAction(
        success: String,
        block: suspend (UuApiClient) -> Unit,
    ) {
        val client = api
        if (client == null) {
            deviceManage.failAction("会话未就绪")
            return
        }
        val removed = deviceManage.action == DeviceManageAction.REMOVE
        deviceManage.updateBusy(true)
        deviceManage.error = null
        lifecycleScope.launch {
            runCatching { withContext(Dispatchers.IO) { block(client) } }
                .onSuccess {
                    deviceManage.finishAction(success)
                    if (removed) {
                        deviceManageOpen = false
                        selectedId.value = ""
                    }
                    refreshDevices()
                }
                .onFailure {
                    deviceManage.failAction(ErrorText.friendly(it, "设备操作失败"))
                }
        }
    }

    private fun currentDestination(): DuoDestination = when (route) {
        AppRoute.Settings -> DuoDestination.SETTINGS
        AppRoute.Account -> DuoDestination.ACCOUNT
        AppRoute.Files -> DuoDestination.FILES
        else -> DuoDestination.DEVICES
    }

    private fun selectDestination(destination: DuoDestination) {
        shellNotice = null
        when (destination) {
            DuoDestination.DEVICES -> {
                if (route == AppRoute.Files) {
                    closeFiles()
                } else if (route != AppRoute.Home) {
                    route = AppRoute.Home
                }
            }

            DuoDestination.FILES -> {
                if (sessionController?.videoTrack == null) {
                    shellNotice = "连接设备后才能传输文件"
                } else {
                    openFiles()
                }
            }

            DuoDestination.SETTINGS -> openSettings()

            DuoDestination.ACCOUNT -> openAccount()
        }
    }

    @Composable
    private fun BrowseShell(
        destination: DuoDestination,
        title: String,
        subtitle: String?,
        actions: List<DuoAction>,
        modeHint: String?,
        confirmLabel: String = "选择",
        backLabel: String = "返回",
        contentFocus: FocusRequester? = null,
        content: @Composable () -> Unit,
    ) {
        val keyLabels = DuoKeys.labels(duoSettings.gamepadStyle)
        LaunchedEffect(shellNotice) {
            val message = shellNotice ?: return@LaunchedEffect
            kotlinx.coroutines.delay(2_200)
            if (shellNotice == message) shellNotice = null
        }
        Box(Modifier.fillMaxSize()) {
            LumaDuoShell(
                destination = destination,
                onDestinationChange = ::selectDestination,
                title = title,
                subtitle = subtitle,
                memberLabel = memberState.label.takeIf { memberState.isVip },
                memberTone = if (memberState.isVip) LumaColors.Vip else LumaColors.Accent,
                actions = actions,
                modeHint = shellNotice ?: modeHint,
                modeTone = when {
                    shellNotice != null -> DuoModeTone.MENU
                    else -> DuoModeTone.LOCAL
                },
                keyHints = listOf(
                    DuoKeyHint(keyLabels.confirm, confirmLabel),
                    DuoKeyHint(keyLabels.back, backLabel),
                ),
                contentFocus = contentFocus,
                content = content,
            )
            if (vipRecovered) {
                val confirmFocus = rememberOverlayInitialFocus()
                DuoOverlay(onDismiss = { vipRecovered = false }) {
                    Column(
                        Modifier.onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                                vipRecovered = false
                                true
                            } else {
                                false
                            }
                        },
                    ) {
                        DuoConfirmPanel(
                            title = "${memberState.label} 已生效",
                            body = if (activeDeviceId != null) {
                                "会员权益已生效。立即重连以应用当前保存的画质与帧率？"
                            } else {
                                "会员权益已生效；下次连接将使用当前保存的画质与帧率。"
                            },
                            confirmLabel = if (activeDeviceId != null) "立即重连" else "知道了",
                            cancelFocus = confirmFocus,
                            onCancel = { vipRecovered = false },
                            onConfirm = {
                                vipRecovered = false
                                if (activeDeviceId != null) reconnectSession()
                            },
                            danger = false,
                        )
                    }
                }
            }
            if (sessionExpired) {
                val loginFocus = rememberOverlayInitialFocus()
                DuoOverlay(onDismiss = {}) {
                    Column {
                        Text(
                            "登录已过期",
                            style = LumaType.titleM,
                            color = LumaColors.Text,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "本机登录状态已失效，请重新扫码或使用短信登录。",
                            style = LumaType.caption,
                            color = LumaColors.Secondary,
                        )
                        Spacer(Modifier.height(16.dp))
                        DuoTextButton(
                            "去登录",
                            onClick = {
                                sessionExpired = false
                                logoutAccount()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            accent = true,
                            focusRequester = loginFocus,
                        )
                    }
                }
            }
        }
    }

    /**
     * One mounted browse shell for the three rail pages. Switching destination keeps the rail,
     * app bar and mode bar in place; only the selected rail item and the content area move.
     */
    @Composable
    private fun ShellHost() {
        val destination = currentDestination().let {
            if (it == DuoDestination.FILES) DuoDestination.DEVICES else it
        }
        // One entry requester per rail page, so "right" from the rail always lands on the
        // page's first control (and the outgoing page can detach its requester mid-transition).
        val pageFocus = remember {
            DuoDestination.entries.associateWith { FocusRequester() }
        }
        // Keep rememberSaveable state (filter, category, scroll) when leaving a rail page.
        val pageState = rememberSaveableStateHolder()
        // Devices page: the app-bar refresh and the detail panel's primary action are linked
        // so Up from either region reaches refresh, and Down from refresh returns to Connect.
        val deviceRefreshFocus = remember { FocusRequester() }
        val deviceConnectFocus = remember { FocusRequester() }
        // Account page mirrors the device page: top-bar refresh plus a right-hand action
        // column, so Up/Down/Left/Right follow the same rules.
        val accountRefreshFocus = remember { FocusRequester() }
        val accountActionFocus = remember { FocusRequester() }
        val title = when (destination) {
            DuoDestination.SETTINGS -> "设置"
            DuoDestination.ACCOUNT -> "账号"
            else -> "设备"
        }
        val subtitle = when (destination) {
            DuoDestination.SETTINGS -> if (settingsTop.label == "关于") {
                "关于 · 版本与许可"
            } else {
                "${settingsTop.label} · 即时保存"
            }

            DuoDestination.ACCOUNT -> "会员权益 · 账号信息"
            else -> "${devices.count { it.online }} / ${devices.size} 在线 · UU 远程"
        }
        val actions = when (destination) {
            DuoDestination.SETTINGS -> emptyList()
            DuoDestination.ACCOUNT -> listOf(
                DuoAction(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "刷新账号",
                    onClick = ::accountRefresh,
                    focusRequester = accountRefreshFocus,
                    focusProperties = {
                        down = accountActionFocus
                        left = accountRefreshFocus
                        right = accountRefreshFocus
                    },
                ),
            )

            else -> listOf(
                DuoAction(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "刷新设备",
                    onClick = ::refreshDevices,
                    focusRequester = deviceRefreshFocus,
                    focusProperties = {
                        // From refresh, Down enters the detail panel's top action. Left/right
                        // stay on the refresh button (a self target is a no-op focus move),
                        // so the horizontal keys never wander into the rail or title bar.
                        down = deviceConnectFocus
                        left = deviceRefreshFocus
                        right = deviceRefreshFocus
                    },
                ),
            )
        }
        val modeHint = when (destination) {
            DuoDestination.SETTINGS -> "→ 选项 · ↑ 分类 · ← 分类"
            DuoDestination.ACCOUNT -> "会员 · → 操作 · ↑ 刷新"
            else -> "选择设备 · → 详情 · ↑ 刷新"
        }
        Box(Modifier.fillMaxSize()) {
            BrowseShell(
                destination = destination,
                title = title,
                subtitle = subtitle,
                actions = actions,
                modeHint = modeHint,
                confirmLabel = "选择",
                backLabel = if (destination == DuoDestination.DEVICES) "退出" else "返回",
                contentFocus = pageFocus[destination],
            ) {
                LumaTabTransition(
                    index = destination.ordinal,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    val page = DuoDestination.entries[
                        index.coerceIn(0, DuoDestination.entries.lastIndex)
                    ]
                    val entryFocus = if (page == destination) pageFocus[page] else null
                    pageState.SaveableStateProvider(page.name) {
                        when (page) {
                            DuoDestination.SETTINGS -> SettingsPageContent(entryFocus)
                            DuoDestination.ACCOUNT -> AccountPageContent(
                                entryFocus = entryFocus,
                                refreshFocus = accountRefreshFocus,
                                actionFocus = accountActionFocus,
                            )
                            else -> DevicesPageContent(
                                entryFocus = entryFocus,
                                refreshFocus = deviceRefreshFocus,
                                connectFocus = deviceConnectFocus,
                            )
                        }
                    }
                }
            }
            // Per-device action sheet. The old full-screen page re-listed every device;
            // this stays scoped to the card that was selected on the device page.
            val managed = selectedDevice()
            if (deviceManageOpen && managed != null) {
                DeviceManageOverlay(
                    device = managed,
                    ui = deviceManage,
                    filesAvailable = activeDeviceId == managed.id &&
                        (sessionController?.protocolReady == true ||
                            sessionController?.videoTrack != null),
                    filesAllowed = !duoSettings.viewOnly,
                    onBeginAction = ::beginDeviceAction,
                    onConfirm = ::confirmDeviceAction,
                    onCancelAction = deviceManage::cancelAction,
                    onFiles = {
                        deviceManageOpen = false
                        val client = sessionController
                        if (activeDeviceId == managed.id &&
                            client?.protocolReady == true &&
                            client.stage != SessionStage.FAILED
                        ) {
                            openFiles()
                        } else {
                            connectForFiles(managed)
                        }
                    },
                    onDismiss = ::closeDeviceManage,
                )
            }
        }
    }

    @Composable
    private fun DevicesPageContent(
        entryFocus: FocusRequester? = null,
        refreshFocus: FocusRequester? = null,
        connectFocus: FocusRequester? = null,
    ) {
        DuoDevicesPage(
            devices = devices,
            selectedId = selectedId.value,
            member = memberState,
            preferenceSummary = preferenceSummary(),
            sessionStatus = homeStatus(),
            loading = devicesLoading,
            error = deviceError,
            onSelect = { selectedId.value = it.id },
            onConnect = ::connectSession,
            onManage = { device ->
                selectedId.value = device.id
                openDeviceManage()
            },
            onPreferences = ::openPreferences,
            onRefresh = ::refreshDevices,
            onAccount = ::openAccount,
            onBack = ::handleBack,
            entryFocus = entryFocus,
            refreshFocus = refreshFocus,
            connectFocus = connectFocus,
            modifier = Modifier.fillMaxSize(),
        )
    }

    @Composable
    private fun SettingsPageContent(entryFocus: FocusRequester? = null) {
        DuoSettingsPage(
            settings = duoSettings,
            member = memberState,
            onSettingsChange = ::updateSettings,
            onRestoreDefaults = { updateSettings(DuoSettings()) },
            onBack = ::closeSettings,
            onTopChanged = { settingsTop = it },
            updateViewModel = updateViewModel,
            onOpenUpdate = ::openUpdateOverlay,
            entryFocus = entryFocus,
            modifier = Modifier.fillMaxSize(),
        )
    }

    /** Debug-only harness: exercises the v2 stream toolkit without a remote host. */
    @Composable
    private fun StreamToolkitPreviewContent() {
        val fakeStats = remember {
            StreamStats(
                fps = 60.0,
                width = 1920,
                height = 1080,
                bitrateMbps = 18.4,
                rttMs = 8.0,
                decodeMs = 4.0,
                jitterMs = 1.2,
                jitterBufferMs = 8.0,
                packetsLost = 0,
                packetsReceived = 12_000,
                droppedFrames = 0,
                firstFrameMs = 420,
                codec = "video/H264",
                elapsedSeconds = 2538,
            )
        }
        val fakeSession = remember {
            SessionController(
                context = this@MainActivity,
                api = UuApiClient(secure, ByteArray(24)),
                scope = lifecycleScope,
                eglContext = { RtcRuntime.eglBase.eglBaseContext },
            )
        }
        LaunchedEffect(Unit) {
            streamingUi.logEvent("连接建立 · 1080p60")
            streamingUi.logEvent("输入直通已开启")
            streamingUi.logEvent("H.264 RTX 已协商")
        }
        StreamToolkit(
            title = "DESKTOP-2GURODP",
            status = "已连接",
            stats = fakeStats,
            ui = streamingUi,
            settings = duoSettings,
            member = memberState,
            session = fakeSession,
            streamChip = "1080p · 60",
            showScreenInput = true,
            onOpenFiles = {},
            onUpdateSettings = ::updateSettings,
            onDisconnect = {},
            onReconnect = {},
            onCopyDiagnostics = {},
            modifier = Modifier.fillMaxSize(),
        )
    }

    private fun previewRemoteEntries(path: String): List<FileEntry> {
        val now = System.currentTimeMillis() / 1000L
        fun dir(name: String, age: Long = 1800L): FileEntry = FileEntry(
            entryType = 0,
            name = name,
            size = 0L,
            modifiedTime = now - age,
            fullPath = FileTransferState.childOf(path, name),
        )

        fun file(name: String, size: Long, age: Long = 3600L): FileEntry = FileEntry(
            entryType = 1,
            name = name,
            size = size,
            modifiedTime = now - age,
            fullPath = FileTransferState.childOf(path, name),
        )

        return when (path) {
            "C:\\" -> listOf(
                dir("Users"), dir("Backups"), dir("Work"),
                file("readme.txt", 2_100),
                file("demo.mp4", 35_400_000, 900),
            )

            "C:\\Users" -> listOf(dir("Public"), dir("sour"), file("notes.txt", 16_800))
            "C:\\Users\\Public" -> listOf(
                dir("Documents"), dir("Pictures"),
                file("report.pdf", 4_800_000, 2400),
            )

            "C:\\Users\\Public\\Documents" -> listOf(
                dir("project"),
                file("plan.docx", 1_200_000, 1200),
                file("data.csv", 8_400_000, 3000),
            )

            "C:\\Users\\Public\\Documents\\project" -> listOf(
                file("readme.md", 4_200),
                file("build.zip", 18_000_000),
            )

            "C:\\Backups" -> listOf(
                dir("old-project"),
                file("photo.zip", 18_200_000),
                file("backup.tar", 64_000_000),
            )

            "C:\\Work" -> listOf(
                dir("spec"),
                file("spec.docx", 1_200_000),
                file("demo.mp4", 35_400_000),
            )

            "D:\\" -> listOf(
                dir("Archive"), dir("Media"), dir("ISO"),
                file("notes.txt", 16_800),
            )

            "D:\\Archive" -> listOf(dir("2025"), file("old.zip", 24_000_000))
            "D:\\Media" -> listOf(dir("Videos"), file("clip.mp4", 48_000_000))
            else -> emptyList()
        }
    }

    /** Debug-only harness for the redesigned file-transfer flow with demo remote/queue data. */
    @Composable
    private fun FilesPreviewContent() {
        val ui = androidx.compose.runtime.remember { FilesUiState() }
        val remote = androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(
                FileTransferState(
                    path = "C:\\Users\\Public\\Documents",
                    entries = previewRemoteEntries("C:\\Users\\Public\\Documents"),
                    drives = listOf("C:\\", "D:\\"),
                ),
            )
        }
        val now = System.currentTimeMillis()
        val tasks = androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateListOf(
                TransferTask(
                    id = 1,
                    direction = TransferDirection.DOWNLOAD,
                    itemType = TransferItemType.FILE,
                    name = "demo.mp4",
                    sourcePath = "C:\\Work\\demo.mp4",
                    destinationDir = "/storage/emulated/0/Download",
                    size = 35_400_000,
                    progress = 0.62f,
                    done = 21_948_000,
                    speedBytesPerSec = 4_200_000,
                    status = QueueTaskStatus.ACTIVE,
                ),
                TransferTask(
                    id = 2,
                    direction = TransferDirection.UPLOAD,
                    itemType = TransferItemType.FILE,
                    name = "photo.zip",
                    sourcePath = "/storage/emulated/0/Download/photo.zip",
                    destinationDir = "C:\\Backups",
                    size = 18_200_000,
                    status = QueueTaskStatus.WAITING,
                ),
                TransferTask(
                    id = 3,
                    direction = TransferDirection.DOWNLOAD,
                    itemType = TransferItemType.FOLDER,
                    name = "spec",
                    sourcePath = "C:\\Work\\spec",
                    destinationDir = "/storage/emulated/0/Documents",
                    size = 12_800_000,
                    status = QueueTaskStatus.WAITING,
                ),
            )
        }
        val history = androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateListOf(
                TransferHistoryItem(
                    id = 11,
                    direction = TransferDirection.DOWNLOAD,
                    itemType = TransferItemType.FILE,
                    name = "report.pdf",
                    sourcePath = "C:\\Users\\Public\\report.pdf",
                    destinationDir = "/storage/emulated/0/Download",
                    size = 4_800_000,
                    status = TransferHistoryStatus.COMPLETED,
                    timestamp = now - 30 * 60 * 1000L,
                    openUri = "content://preview/report.pdf",
                    mime = "application/pdf",
                ),
                TransferHistoryItem(
                    id = 12,
                    direction = TransferDirection.UPLOAD,
                    itemType = TransferItemType.FILE,
                    name = "big.iso",
                    sourcePath = "/storage/emulated/0/Download/big.iso",
                    destinationDir = "D:\\ISO",
                    size = 512_000_000,
                    status = TransferHistoryStatus.FAILED,
                    message = "连接中断",
                    timestamp = now - 85 * 60 * 1000L,
                ),
                TransferHistoryItem(
                    id = 13,
                    direction = TransferDirection.UPLOAD,
                    itemType = TransferItemType.FILE,
                    name = "notes.txt",
                    sourcePath = "/storage/emulated/0/Download/notes.txt",
                    destinationDir = "C:\\Users\\Public",
                    size = 16_800,
                    status = TransferHistoryStatus.COMPLETED,
                    timestamp = now - 150 * 60 * 1000L,
                ),
                TransferHistoryItem(
                    id = 14,
                    direction = TransferDirection.DOWNLOAD,
                    itemType = TransferItemType.FILE,
                    name = "old.zip",
                    sourcePath = "C:\\Backups\\old.zip",
                    destinationDir = "/storage/emulated/0/Download",
                    size = 24_000_000,
                    status = TransferHistoryStatus.CANCELED,
                    message = "已取消",
                    timestamp = now - 26 * 60 * 60 * 1000L,
                ),
            )
        }
        var nextId by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(1000L) }

        fun showRemote(path: String) {
            remote.value = remote.value.copy(
                path = path,
                entries = previewRemoteEntries(path),
                loading = false,
                error = null,
            )
        }

        fun enqueue(newTasks: List<TransferTask>, notice: String) {
            val list = newTasks.toMutableList()
            if (tasks.none { it.status == QueueTaskStatus.ACTIVE } && list.isNotEmpty()) {
                list[0] = list[0].copy(status = QueueTaskStatus.ACTIVE)
            }
            tasks.addAll(list)
            ui.clearRemoteSelection()
            ui.clearLocalSelection()
            ui.clearPendingTransfer()
            localFilesUi.close()
            ui.screen = FilesScreenPage.QUEUE
            ui.queueTab = FilesQueueTab.QUEUE
            ui.notice = notice
        }

        androidx.compose.runtime.LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(900)
                val idx = tasks.indexOfFirst { it.status == QueueTaskStatus.ACTIVE }
                if (idx >= 0) {
                    val task = tasks[idx]
                    val next = (task.progress + 0.03f).coerceAtMost(1f)
                    if (next >= 1f) {
                        tasks.removeAt(idx)
                        history.add(
                            0,
                            TransferHistoryItem(
                                id = nextId++,
                                direction = task.direction,
                                itemType = task.itemType,
                                name = task.name,
                                sourcePath = task.sourcePath,
                                destinationDir = task.destinationDir,
                                size = task.size,
                                status = TransferHistoryStatus.COMPLETED,
                                timestamp = System.currentTimeMillis(),
                                openUri = if (task.direction == TransferDirection.DOWNLOAD &&
                                    task.itemType == TransferItemType.FILE
                                ) {
                                    "content://preview/${task.name}"
                                } else {
                                    null
                                },
                                mime = if (task.direction == TransferDirection.DOWNLOAD) {
                                    "application/octet-stream"
                                } else {
                                    null
                                },
                            ),
                        )
                        val nextIdx = tasks.indexOfFirst { it.status == QueueTaskStatus.WAITING }
                        if (nextIdx >= 0) {
                            tasks[nextIdx] = tasks[nextIdx].copy(
                                status = QueueTaskStatus.ACTIVE,
                                progress = 0f,
                            )
                        }
                    } else {
                        tasks[idx] = task.copy(
                            progress = next,
                            done = (task.size * next).toLong(),
                            speedBytesPerSec = 4_200_000,
                        )
                    }
                }
            }
        }

        fun previewBack() {
            if (ui.pathEditorOpen) {
                ui.closePathEditor()
                return
            }
            when (ui.screen) {
                FilesScreenPage.HOME -> ui.notice = "预览：返回"
                FilesScreenPage.QUEUE -> ui.screen = FilesScreenPage.HOME
                FilesScreenPage.DOWNLOAD_REMOTE -> {
                    ui.clearPendingTransfer()
                    ui.screen = FilesScreenPage.HOME
                }

                FilesScreenPage.DOWNLOAD_LOCAL -> {
                    localFilesUi.close()
                    ui.clearPendingTransfer()
                    ui.screen = FilesScreenPage.DOWNLOAD_REMOTE
                }

                FilesScreenPage.UPLOAD_LOCAL -> {
                    ui.clearLocalSelection()
                    ui.clearPendingTransfer()
                    localFilesUi.close()
                    ui.screen = FilesScreenPage.HOME
                }

                FilesScreenPage.UPLOAD_REMOTE -> {
                    ui.clearPendingTransfer()
                    ui.screen = FilesScreenPage.UPLOAD_LOCAL
                }
            }
        }

        FileTransferFlowScreen(
            filesUi = ui,
            localFilesUi = localFilesUi,
            remoteState = remote.value,
            tasks = tasks,
            history = history,
            deviceName = "DESKTOP-2GURODP",
            onBack = ::previewBack,
            onOpenQueue = {
                ui.screen = FilesScreenPage.QUEUE
                ui.queueTab = FilesQueueTab.QUEUE
            },
            onStartRemoteDownload = {
                ui.clearRemoteSelection()
                ui.clearPendingTransfer()
                localFilesUi.close()
                ui.screen = FilesScreenPage.DOWNLOAD_REMOTE
                showRemote(remote.value.path)
            },
            onStartLocalUpload = {
                ui.clearLocalSelection()
                ui.clearPendingTransfer()
                ui.screen = FilesScreenPage.UPLOAD_LOCAL
                startLocalFlow(LocalPickerMode.UPLOAD)
            },
            onCancelTask = { task ->
                tasks.removeAll { it.id == task.id }
                history.add(
                    0,
                    TransferHistoryItem(
                        id = nextId++,
                        direction = task.direction,
                        itemType = task.itemType,
                        name = task.name,
                        sourcePath = task.sourcePath,
                        destinationDir = task.destinationDir,
                        size = task.size,
                        status = TransferHistoryStatus.CANCELED,
                        message = "已取消",
                        timestamp = System.currentTimeMillis(),
                    ),
                )
                val nextIdx = tasks.indexOfFirst { it.status == QueueTaskStatus.ACTIVE }
                if (nextIdx < 0) {
                    val waiting = tasks.indexOfFirst { it.status == QueueTaskStatus.WAITING }
                    if (waiting >= 0) {
                        tasks[waiting] = tasks[waiting].copy(status = QueueTaskStatus.ACTIVE, progress = 0f)
                    }
                }
                ui.notice = "已取消 ${task.name}"
            },
            onRetryHistory = { item ->
                history.removeAll { it.id == item.id }
                tasks.add(
                    TransferTask(
                        id = nextId++,
                        direction = item.direction,
                        itemType = item.itemType,
                        name = item.name,
                        sourcePath = item.sourcePath,
                        destinationDir = item.destinationDir,
                        size = item.size,
                    ),
                )
                if (tasks.none { it.status == QueueTaskStatus.ACTIVE }) {
                    val first = tasks.indexOfFirst { it.status == QueueTaskStatus.WAITING }
                    if (first >= 0) tasks[first] = tasks[first].copy(status = QueueTaskStatus.ACTIVE)
                }
                ui.screen = FilesScreenPage.QUEUE
                ui.queueTab = FilesQueueTab.QUEUE
                ui.notice = "已重新加入队列"
            },
            onDeleteHistory = { item -> history.removeAll { it.id == item.id } },
            onClearHistory = {
                history.clear()
                ui.clearHistoryConfirm = false
                ui.notice = "已清空历史"
            },
            onOpenHistory = { item -> ui.notice = "预览：打开 ${item.name}" },
            onOpenRemoteFolder = { entry ->
                showRemote(entry.fullPath.ifBlank { FileTransferState.childOf(remote.value.path, entry.name) })
            },
            onRemoteDrive = { path -> ui.clearPendingBackSelection(); showRemote(path) },
            onRemoteUp = {
                val parent = FileTransferState.parentOf(remote.value.path)
                if (parent != null) showRemote(parent)
            },
            onRemoteRefresh = { showRemote(remote.value.path) },
            onOpenPathEditor = { ui.openPathEditor(remote.value.path) },
            onConfirmPath = {
                val target = normalizeRemotePath(ui.pathDraft.text, remote.value.path)
                if (target == null) {
                    ui.error = "请输入路径"
                } else {
                    ui.error = null
                    ui.closePathEditor()
                    showRemote(target)
                }
            },
            onClosePathEditor = { ui.closePathEditor() },
            onToggleRemotePick = { entry -> ui.toggleRemotePick(entry, remote.value.path) },
            onRemoteNext = {
                if (ui.remotePicks.isNotEmpty()) {
                    ui.beginDownloadPending()
                    ui.screen = FilesScreenPage.DOWNLOAD_LOCAL
                    startLocalFlow(LocalPickerMode.DOWNLOAD)
                }
            },
            onRemoteUploadHere = {
                val pending = ui.pendingTransfer?.takeIf { it.upload }?.items.orEmpty()
                if (pending.isNotEmpty()) {
                    enqueue(
                        pending.map { pick ->
                            TransferTask(
                                id = nextId++,
                                direction = TransferDirection.UPLOAD,
                                itemType = if (pick.isDirectory) TransferItemType.FOLDER else TransferItemType.FILE,
                                name = pick.name,
                                sourcePath = pick.path,
                                destinationDir = remote.value.path,
                                size = pick.size,
                            )
                        },
                        "已加入队列 · ${pending.size} 项",
                    )
                }
            },
            onRequestPermission = ::requestLocalPermission,
            onSelectLocalVolume = ::selectLocalRoot,
            onLocalUp = ::localFlowUp,
            onLocalRefresh = ::refreshLocal,
            onOpenLocalEntry = ::openLocalEntry,
            onLocalNext = {
                if (ui.localPicks.isNotEmpty()) {
                    ui.beginUploadPending()
                    ui.screen = FilesScreenPage.UPLOAD_REMOTE
                    showRemote(remote.value.path)
                }
            },
            onLocalDownloadHere = {
                val pending = ui.pendingTransfer?.takeIf { !it.upload }?.items.orEmpty()
                val location = localFilesUi.current
                if (pending.isNotEmpty() && location != null) {
                    enqueue(
                        pending.map { pick ->
                            TransferTask(
                                id = nextId++,
                                direction = TransferDirection.DOWNLOAD,
                                itemType = if (pick.isDirectory) TransferItemType.FOLDER else TransferItemType.FILE,
                                name = pick.name,
                                sourcePath = pick.path,
                                destinationDir = location.path,
                                size = pick.size,
                            )
                        },
                        "已加入队列 · ${pending.size} 项",
                    )
                }
            },
            onClearMessage = {
                ui.error = null
                ui.notice = null
            },
            modifier = Modifier.fillMaxSize(),
        )
    }

    /** Debug-only harness for the read-only top overview. */
    @Composable
    private fun FilesTopPreviewContent() {
        val ui = androidx.compose.runtime.remember { FilesUiState() }
        val local = androidx.compose.runtime.remember { LocalFilesUiState() }
        val now = System.currentTimeMillis()
        val tasks = androidx.compose.runtime.remember {
            listOf(
                TransferTask(
                    id = 1,
                    direction = TransferDirection.DOWNLOAD,
                    itemType = TransferItemType.FILE,
                    name = "demo.mp4",
                    sourcePath = "C:\\Work\\demo.mp4",
                    destinationDir = "/storage/emulated/0/Download",
                    size = 35_400_000,
                    progress = 0.62f,
                    done = 21_948_000,
                    status = QueueTaskStatus.ACTIVE,
                ),
                TransferTask(
                    id = 2,
                    direction = TransferDirection.UPLOAD,
                    itemType = TransferItemType.FILE,
                    name = "photo.zip",
                    sourcePath = "/storage/emulated/0/Download/photo.zip",
                    destinationDir = "C:\\Backups",
                    size = 18_200_000,
                    status = QueueTaskStatus.WAITING,
                ),
            )
        }
        val history = androidx.compose.runtime.remember {
            listOf(
                TransferHistoryItem(
                    id = 11,
                    direction = TransferDirection.DOWNLOAD,
                    itemType = TransferItemType.FILE,
                    name = "report.pdf",
                    sourcePath = "C:\\Users\\Public\\report.pdf",
                    destinationDir = "/storage/emulated/0/Download",
                    size = 4_800_000,
                    status = TransferHistoryStatus.COMPLETED,
                    timestamp = now - 1800_000,
                ),
                TransferHistoryItem(
                    id = 12,
                    direction = TransferDirection.UPLOAD,
                    itemType = TransferItemType.FILE,
                    name = "big.iso",
                    sourcePath = "/storage/emulated/0/Download/big.iso",
                    destinationDir = "D:\\ISO",
                    size = 512_000_000,
                    status = TransferHistoryStatus.FAILED,
                    message = "连接中断",
                    timestamp = now - 3600_000,
                ),
                TransferHistoryItem(
                    id = 14,
                    direction = TransferDirection.DOWNLOAD,
                    itemType = TransferItemType.FILE,
                    name = "old.zip",
                    sourcePath = "C:\\Backups\\old.zip",
                    destinationDir = "/storage/emulated/0/Download",
                    size = 24_000_000,
                    status = TransferHistoryStatus.CANCELED,
                    message = "已取消",
                    timestamp = now - 7200_000,
                ),
            )
        }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            when (intent.getStringExtra("shell_preview_view")) {
                "queue" -> ui.screen = FilesScreenPage.QUEUE
                "history" -> {
                    ui.screen = FilesScreenPage.QUEUE
                    ui.queueTab = FilesQueueTab.HISTORY
                }

                "download1" -> {
                    ui.screen = FilesScreenPage.DOWNLOAD_REMOTE
                    ui.toggleRemotePick(
                        FileEntry(1, "report.pdf", 4_800_000, 0, "C:\\report.pdf"),
                        "C:\\",
                    )
                }

                "download2" -> {
                    ui.toggleRemotePick(
                        FileEntry(1, "report.pdf", 4_800_000, 0, "C:\\report.pdf"),
                        "C:\\",
                    )
                    ui.beginDownloadPending()
                    local.open(LocalPickerMode.DOWNLOAD, "C:\\", emptyList())
                    local.beginAt(LocalLocation("internal", "本机存储", "/storage/emulated/0"))
                    local.push(LocalLocation("internal", "Download", "/storage/emulated/0/Download"))
                    ui.screen = FilesScreenPage.DOWNLOAD_LOCAL
                }

                "upload1" -> {
                    ui.screen = FilesScreenPage.UPLOAD_LOCAL
                    local.open(LocalPickerMode.UPLOAD, "C:\\", emptyList())
                    local.beginAt(LocalLocation("internal", "本机存储", "/storage/emulated/0"))
                }

                "upload2" -> {
                    ui.toggleLocalPick(
                        LocalEntry("report.pdf", false, 4_800_000, 0, "/storage/emulated/0/Download/report.pdf"),
                    )
                    ui.beginUploadPending()
                    local.open(LocalPickerMode.UPLOAD, "C:\\", emptyList())
                    local.beginAt(LocalLocation("internal", "本机存储", "/storage/emulated/0"))
                    ui.screen = FilesScreenPage.UPLOAD_REMOTE
                }
            }
        }
        FileTransferTopOverview(
            filesUi = ui,
            localFilesUi = local,
            tasks = tasks,
            history = history,
            remotePath = "C:\\Users\\Public\\Documents",
            deviceName = "DESKTOP-2GURODP",
            modifier = Modifier.fillMaxSize(),
        )
    }

    @Composable
    private fun AccountPageContent(
        entryFocus: FocusRequester? = null,
        refreshFocus: FocusRequester? = null,
        actionFocus: FocusRequester? = null,
    ) {
        DuoAccountPage(
            accountName = accountName,
            member = memberState,
            deviceCount = devices.size,
            onlineCount = devices.count { it.online },
            version = "v${BuildConfig.VERSION_NAME}",
            status = homeStatus(),
            onRefresh = ::accountRefresh,
            onLogout = ::logoutAccount,
            onBack = ::closeAccount,
            entryFocus = entryFocus,
            refreshFocus = refreshFocus,
            actionFocus = actionFocus,
            modifier = Modifier.fillMaxSize(),
        )
    }

    private fun openAccount() {
        route = AppRoute.Account
        accountIndex = 0
        accountConfirmLogout = false
    }

    private fun closeAccount() {
        route = AppRoute.Home
        accountConfirmLogout = false
    }

    private fun openMembershipPage() {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://uuyc.163.com/membership/")))
        }
    }

    private fun startLocalFlow(mode: LocalPickerMode) {
        localFilesUi.open(mode = mode, remoteDir = sessionController?.fileState?.path.orEmpty(), pending = emptyList())
        if (LocalFileAccess.hasAllFilesAccess(this)) {
            showLocalVolumes()
        } else {
            localFilesUi.showPermissionPrompt()
        }
    }

    private fun startDownloadFlow() {
        val client = sessionController ?: return
        if (duoSettings.viewOnly) return
        filesUi.error = null
        filesUi.notice = null
        filesUi.clearRemoteSelection()
        filesUi.clearPendingTransfer()
        localFilesUi.close()
        filesUi.screen = FilesScreenPage.DOWNLOAD_REMOTE
        filesUi.clearPendingBackSelection()
        filesUi.select(0)
        client.listFiles(client.fileState.path)
    }

    private fun startUploadFlow() {
        if (duoSettings.viewOnly) return
        filesUi.error = null
        filesUi.notice = null
        filesUi.clearLocalSelection()
        filesUi.clearPendingTransfer()
        filesUi.screen = FilesScreenPage.UPLOAD_LOCAL
        startLocalFlow(LocalPickerMode.UPLOAD)
    }

    private fun downloadFlowNext() {
        if (filesUi.remotePicks.isEmpty()) return
        filesUi.beginDownloadPending()
        filesUi.screen = FilesScreenPage.DOWNLOAD_LOCAL
        startLocalFlow(LocalPickerMode.DOWNLOAD)
    }

    private fun uploadFlowNext() {
        if (filesUi.localPicks.isEmpty()) return
        val client = sessionController ?: return
        filesUi.beginUploadPending()
        filesUi.screen = FilesScreenPage.UPLOAD_REMOTE
        filesUi.clearPendingBackSelection()
        filesUi.select(0)
        client.listFiles(client.fileState.path)
    }

    private fun downloadFlowEnqueue() {
        val client = sessionController ?: return
        if (duoSettings.viewOnly) {
            filesUi.error = "仅观看模式下不能传输文件"
            return
        }
        val pending = filesUi.pendingTransfer?.takeIf { !it.upload } ?: return
        val location = localFilesUi.current
        if (location == null) {
            localFilesUi.reportError("请选择保存文件夹")
            return
        }
        if (pending.items.isEmpty()) return
        val tasks = pending.items.map { pick ->
            TransferTask(
                direction = TransferDirection.DOWNLOAD,
                itemType = if (pick.isDirectory) TransferItemType.FOLDER else TransferItemType.FILE,
                name = pick.name,
                sourcePath = pick.path,
                destinationDir = location.path,
                size = pick.size,
            )
        }
        val added = client.enqueueTransfers(tasks)
        if (added > 0) {
            filesUi.clearRemoteSelection()
            filesUi.clearPendingTransfer()
            localFilesUi.close()
            filesUi.screen = FilesScreenPage.QUEUE
            filesUi.queueTab = FilesQueueTab.QUEUE
            filesUi.notice = "已加入队列 · $added 项"
        } else {
            localFilesUi.reportError(client.fileState.error ?: "无法加入传输队列")
        }
    }

    private fun uploadFlowEnqueue() {
        val client = sessionController ?: return
        if (duoSettings.viewOnly) {
            filesUi.error = "仅观看模式下不能传输文件"
            return
        }
        val pending = filesUi.pendingTransfer?.takeIf { it.upload } ?: return
        if (pending.items.isEmpty()) return
        val remoteDir = client.fileState.path.ifBlank { "C:\\" }
        val tasks = pending.items.map { pick ->
            TransferTask(
                direction = TransferDirection.UPLOAD,
                itemType = if (pick.isDirectory) TransferItemType.FOLDER else TransferItemType.FILE,
                name = pick.name,
                sourcePath = pick.path,
                destinationDir = remoteDir,
                size = pick.size,
            )
        }
        val added = client.enqueueTransfers(tasks)
        if (added > 0) {
            filesUi.clearLocalSelection()
            filesUi.clearPendingTransfer()
            localFilesUi.close()
            filesUi.screen = FilesScreenPage.QUEUE
            filesUi.queueTab = FilesQueueTab.QUEUE
            filesUi.notice = "已加入队列 · $added 项"
        } else {
            filesUi.error = client.fileState.error ?: "无法加入传输队列"
        }
    }

    private fun filesFlowBack() {
        if (filesUi.pathEditorOpen) {
            filesUi.closePathEditor()
            return
        }
        if (filesUi.clearHistoryConfirm) {
            filesUi.clearHistoryConfirm = false
            return
        }
        when (filesUi.screen) {
            FilesScreenPage.HOME -> closeFiles()
            FilesScreenPage.QUEUE -> {
                filesUi.screen = FilesScreenPage.HOME
            }

            FilesScreenPage.DOWNLOAD_REMOTE -> {
                filesUi.clearPendingTransfer()
                filesUi.screen = FilesScreenPage.HOME
            }

            FilesScreenPage.DOWNLOAD_LOCAL -> {
                localFilesUi.close()
                filesUi.clearPendingTransfer()
                filesUi.screen = FilesScreenPage.DOWNLOAD_REMOTE
            }

            FilesScreenPage.UPLOAD_LOCAL -> {
                filesUi.clearLocalSelection()
                filesUi.clearPendingTransfer()
                localFilesUi.close()
                filesUi.screen = FilesScreenPage.HOME
            }

            FilesScreenPage.UPLOAD_REMOTE -> {
                filesUi.clearPendingTransfer()
                filesUi.screen = FilesScreenPage.UPLOAD_LOCAL
            }
        }
    }

    private fun openRemoteFlowPath(path: String) {
        val client = sessionController ?: return
        filesUi.error = null
        filesUi.clearPendingBackSelection()
        filesUi.select(0)
        client.listFiles(path)
    }

    private fun openRemoteFlowFolder(entry: FileEntry) {
        val client = sessionController ?: return
        val target = entry.fullPath.ifBlank {
            FileTransferState.childOf(client.fileState.path, entry.name)
        }
        openRemoteFlowPath(target)
    }

    private fun remoteFlowUp() {
        val client = sessionController ?: return
        val parent = client.fileState.parentPath() ?: return
        val child = pathLeafName(client.fileState.path)
        if (child != null) {
            filesUi.rememberBackSelection(parent, child)
        } else {
            filesUi.clearPendingBackSelection()
        }
        filesUi.select(0)
        client.listFiles(parent)
    }

    private fun localFlowUp() {
        if (!localFilesUi.visible) return
        val target = localFilesUi.pop() ?: return
        loadLocal(target)
    }

    private fun openHistoryItem(item: TransferHistoryItem) {
        if (item.status != TransferHistoryStatus.COMPLETED ||
            item.direction != TransferDirection.DOWNLOAD ||
            item.itemType != TransferItemType.FILE
        ) {
            filesUi.error = "该记录没有可打开的本地文件"
            return
        }
        val openUri = item.openUri
        if (openUri.isNullOrBlank()) {
            filesUi.error = "无法生成文件打开地址"
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(
                Uri.parse(openUri),
                item.mime ?: "application/octet-stream",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val options = ActivityOptions.makeBasic()
        presentation?.display?.let { options.setLaunchDisplayId(it.displayId) }
        runCatching { startActivity(intent, options.toBundle()) }
            .onFailure { filesUi.error = "没有可打开此文件的应用" }
    }

    private fun openFiles() {
        val client = sessionController ?: return
        if ((client.videoTrack == null && !client.protocolReady) ||
            route == AppRoute.Files ||
            duoSettings.viewOnly
        ) {
            return
        }
        filesReturnRoute = AppRoute.Home
        filesUi.reset()
        localFilesUi.close()
        route = AppRoute.Files
        client.listFiles()
    }

    private fun closeFiles() {
        localFilesUi.close()
        if (fileOnlySession) {
            disconnectSession()
            return
        }
        route = filesReturnRoute
        filesReturnRoute = AppRoute.Home
    }

    /** Returns to the parent listing and restores the cursor to the folder we just left. */
    private fun goToParentWithSelection() {
        val client = sessionController ?: return
        val parent = client.fileState.parentPath()
        if (parent == null) {
            closeFiles()
            return
        }
        val child = pathLeafName(client.fileState.path)
        if (child != null) {
            filesUi.rememberBackSelection(parent, child)
        } else {
            filesUi.clearPendingBackSelection()
        }
        filesUi.select(0)
        client.listFiles(parent)
    }

    private fun moveAccountSelection(delta: Int) {
        accountIndex = (accountIndex + delta + 3) % 3
        accountConfirmLogout = false
    }

    private fun activateAccount() {
        when (accountIndex) {
            0 -> accountRefresh()
            1 -> accountLogout()
            2 -> accountBack()
        }
    }

    private fun accountRefresh() {
        accountIndex = 0
        accountConfirmLogout = false
        refreshDevices()
        api?.let { client ->
            lifecycleScope.launch { loadAccountInfo(client) }
        }
    }

    private fun accountLogout() {
        accountIndex = 1
        if (accountConfirmLogout) logoutAccount() else accountConfirmLogout = true
    }

    private fun accountBack() {
        accountIndex = 2
        closeAccount()
    }

    private fun logoutAccount() {
        sessionController?.disconnect()
        activeDeviceId = null
        activeDeviceName = null
        route = AppRoute.Home
        settingsReturnRoute = AppRoute.Home
        showHelp = false
        streamingUi.resetForNewSession()
        secure.clearSession()
        devices = emptyList()
        selectedId.value = ""
        deviceError = null
        devicesLoading = false
        accountName = "本机账号"
        memberState = MemberState()
        settingsTop = DuoSettingsTop("画面", "画质、帧率与缩放", emptyList())
        shellNotice = null
        vipRecovered = false
        sessionExpired = false
        homeInitialFocusApplied = false
        accountConfirmLogout = false
        loginController?.dispose()
        loginController = api?.let { client ->
            LoginController(
                api = client,
                scope = lifecycleScope,
                onLoggedIn = { hasToken = true },
            )
        }
        hasToken = false
    }

    private fun updateSettings(next: DuoSettings) {
        val previous = duoSettings
        host.screenMode = next.screenMode
        host.singleHost = next.singleHost
        // Keep persistence in sync with the layout actually in use. A stale AUTO/singleHost
        // snapshot must not overwrite a manual single-screen choice when an unrelated row changes.
        val resolved = next.copy(
            screenMode = when {
                next.screenMode == ScreenMode.AUTO && host.layout != HostLayout.DUAL -> ScreenMode.SINGLE
                else -> next.screenMode
            },
            singleHost = when (host.layout) {
                HostLayout.SINGLE_TOP -> SingleHost.TOP
                HostLayout.SINGLE_BOTTOM -> SingleHost.BOTTOM
                else -> next.singleHost
            },
            gamepadPassthrough = true,
            gamepadEmulation = "off",
        )
        duoSettings = resolved
        if (resolved.autoCheckUpdate && !previous.autoCheckUpdate) {
            updateViewModel.autoCheckIfEnabled(true)
        }
        if (devices.isNotEmpty()) {
            devices = sortDevices(
                devices,
                DeviceSort.fromStorage(resolved.deviceSort),
                resolved.recentDeviceIds,
            )
        }
        if (resolved.audio != previous.audio) {
            sessionController?.setAudioPlayout(resolved.audio && !streamingUi.muted)
        }
        sessionController?.configure(
            gamepadPassthrough = resolved.gamepadPassthrough,
            gamepadVibration = resolved.vibration,
            autoReconnect = resolved.autoReconnect,
            clipboardSync = resolved.clipboardSync,
            gamepadDeadzone = resolved.gamepadDeadzone,
            invertLeftY = resolved.invertLeftY,
            invertRightY = resolved.invertRightY,
            viewOnly = resolved.viewOnly,
            gamepadEmulation = resolved.gamepadEmulation,
            audioPlayback = resolved.audio && !streamingUi.muted,
            lockOnDisconnect = resolved.lockOnDisconnect,
            codec = resolved.codec,
            trueColor = resolved.trueColor,
            hdr = resolved.hdr,
        )
        lifecycleScope.launch { settingsStore.save(resolved) }
    }

    private fun refreshDevices() {
        lifecycleScope.launch { loadDevices() }
    }

    private fun homeStatus(): String? =
        sessionController?.message
            ?: deviceError
            ?: if (devicesLoading) "正在加载设备…" else null

    private fun preferenceSummary(): String {
        val effective = memberState.effective(duoSettings)
        val resolution = when (effective.resolution) {
            "1280x720" -> "720p"
            else -> "1080p"
        }
        val quality = when (effective.quality) {
            "smooth" -> "流畅"
            "standard" -> "清晰"
            "bluray" -> "原画"
            else -> "高清"
        }
        val bitrate = if (effective.bitrateMbps <= 0) "自动码率" else "${effective.bitrateMbps} Mbps"
        return "$resolution · ${effective.fps} FPS · $quality · $bitrate"
    }

    private fun isAuthExpired(error: Throwable?): Boolean =
        generateSequence(error) { it.cause }.any { it is UuApiClient.AuthExpiredException }

    private suspend fun loadDevices() {
        val client = api ?: return
        devicesLoading = true
        deviceError = null
        try {
            val remote = withContext(Dispatchers.IO) { client.getDevices() }
            devices = sortDevices(
                remote.map { it.toUi() },
                DeviceSort.fromStorage(duoSettings.deviceSort),
                duoSettings.recentDeviceIds,
            )
        } catch (e: Exception) {
            if (isAuthExpired(e)) {
                sessionExpired = true
            } else {
                deviceError = ErrorText.friendly(e, "设备列表获取失败")
            }
        } finally {
            devicesLoading = false
        }
    }

    private suspend fun loadAccountInfo(client: UuApiClient) {
        runCatching {
            val info = withContext(Dispatchers.IO) { client.getUserInfo() }
            val user = info.get("user")?.takeIf { it.isJsonObject }?.asJsonObject ?: info
            val name = user.get("nickname")?.takeIf { !it.isJsonNull }?.asString
                ?: user.get("user_name")?.takeIf { !it.isJsonNull }?.asString
                ?: user.get("mobile")?.takeIf { !it.isJsonNull }?.asString
            name to MemberState.parse(user)
        }.onSuccess { (name, member) ->
            if (!name.isNullOrBlank()) accountName = name
            val previous = memberState
            if (previous.known && member.known && member.tier.ordinal > previous.tier.ordinal) {
                vipRecovered = true
            }
            memberState = member
        }.onFailure {
            if (isAuthExpired(it)) sessionExpired = true
        }
    }

    private fun UuApiClient.Device.toUi(): DemoDevice = DemoDevice(
        id = id,
        name = name,
        os = os,
        online = online,
        lastSeen = formatLastSeen(lastSeen) ?: "—",
        resolution = raw.get("resolution")?.let {
            if (it.isJsonPrimitive) runCatching { it.asString }.getOrNull() else null
        } ?: "—",
        shared = shared,
    )

    private fun formatLastSeen(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val number = value.toLongOrNull() ?: return value
        val millis = if (number < 10_000_000_000L) number * 1000L else number
        return runCatching {
            SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
        }.getOrNull()
    }

    private data class CaptureSpec(
        val width: Int,
        val height: Int,
        val fps: Int,
        val quality: Int,
        val bitrateMbps: Int,
        val codec: String,
        val trueColor: Boolean,
        val hdr: Boolean,
    )

    private fun DuoSettings.captureSpec(): CaptureSpec {
        val (width, height) = when (resolution) {
            "1280x720" -> 1280 to 720
            else -> 1920 to 1080
        }
        val qualityValue = when (quality) {
            "smooth" -> 1
            "standard" -> 2
            "bluray" -> 4
            else -> 3
        }
        return CaptureSpec(
            width = width,
            height = height,
            fps = fps,
            quality = qualityValue,
            bitrateMbps = bitrateMbps,
            codec = if (codec == "h265") "h265" else "h264",
            trueColor = trueColor,
            hdr = hdr,
        )
    }

    private fun localDisplaySize(): Pair<Int, Int> {
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun DuoSettings.toConnectOptions(fileTransfer: Boolean = false): ByteArray {
        val spec = captureSpec()
        val (localWidth, localHeight) = localDisplaySize()
        return ConnectOptions.encode(
            width = spec.width,
            height = spec.height,
            localWidth = localWidth,
            localHeight = localHeight,
            fps = spec.fps,
            quality = spec.quality,
            maxBitrateMbps = spec.bitrateMbps,
            codec = spec.codec,
            trueColor = spec.trueColor,
            hdr = spec.hdr,
            captureType = if (fileTransfer) {
                ConnectOptions.CAPTURE_FILE_TRANSFER
            } else {
                ConnectOptions.CAPTURE_DESKTOP
            },
            typeValue = if (fileTransfer) 0 else -1,
            deviceId = secure.deviceId(),
        )
    }

    private fun DuoSettings.toStreamerData(): String {
        val spec = captureSpec()
        val (localWidth, localHeight) = localDisplaySize()
        return StreamerCapability.encode(
            localWidth = localWidth,
            localHeight = localHeight,
            width = spec.width,
            height = spec.height,
            fps = spec.fps,
            quality = spec.quality,
            codec = spec.codec,
            trueColor = spec.trueColor,
            hdr = spec.hdr,
        )
    }

    private fun selectHost(layout: HostLayout) {
        val mode: ScreenMode
        val single: SingleHost
        when (layout) {
            HostLayout.DUAL -> {
                host.useDual()
                mode = ScreenMode.DUAL
                single = SingleHost.AUTO
            }

            HostLayout.SINGLE_TOP -> {
                host.useSingleTop()
                mode = ScreenMode.SINGLE
                single = SingleHost.TOP
            }

            HostLayout.SINGLE_BOTTOM -> {
                host.useSingleBottom()
                mode = ScreenMode.SINGLE
                single = SingleHost.BOTTOM
            }
        }
        lifecycleScope.launch {
            settingsStore.setScreenMode(mode)
            settingsStore.setSingleHost(single)
        }
    }

    private fun handleBack() {
        if (host.layout == HostLayout.SINGLE_BOTTOM) {
            // Never leave a black top Activity behind: return to the top single layout.
            host.useSingleTop()
        } else {
            finish()
        }
    }

    private fun openUpdateOverlay() {
        updateOverlayOpen = true
    }

    private fun closeUpdateOverlay() {
        if (updateViewModel.state.value is UpdateUiState.Downloading) {
            updateViewModel.cancelDownload()
        }
        updateOverlayOpen = false
    }

    private fun handleSystemBack() {
        if (updateOverlayOpen) {
            closeUpdateOverlay()
            return
        }
        if (showHelp) {
            showHelp = false
            return
        }
        if (!hasToken) {
            handleLoginBack()
            return
        }
        if (route == AppRoute.Files) {
            filesFlowBack()
            return
        }
        if (localFilesUi.visible) {
            localBack()
            return
        }
        when (route) {
            AppRoute.Settings -> closeSettings()
            AppRoute.Account -> closeAccount()
            AppRoute.Files -> filesFlowBack()

            AppRoute.Devices -> closeDeviceManage()

            AppRoute.Home -> {
                if (sessionController?.videoTrack != null) {
                    streamingUi.localMenu = true
                } else {
                    handleBack()
                }
            }
        }
    }

    private fun handleLoginBack() {
        val controller = loginController
        when {
            controller?.editing == true -> controller.editing = false
            controller?.mode == LoginMode.SMS -> controller.switchMode(LoginMode.QR)
            host.layout == HostLayout.SINGLE_BOTTOM -> host.useSingleTop()
            else -> finish()
        }
    }

    private fun dismissPresentation() {
        if (presentation?.isShowing == true) {
            presentation?.dismiss()
        }
        presentation = null
    }

    private fun currentStage(): Stage = when {
        !hasKey -> Stage.KEY_SETUP
        !hasToken -> Stage.LOGIN
        else -> Stage.HOME
    }

    /**
     * Owns the bottom window. Like BiliDuo's SecondScreenController, the Presentation is
     * created once and reused: its content reads stage/layout from Compose state, so login
     * and route changes recompose in place. Only a host-layout change adds or removes the
     * window. Called from onStart so the bottom panel is created before the first frame
     * instead of after the first composition.
     */
    private fun syncPresentation() {
        if (currentStage() == Stage.KEY_SETUP || host.layout == HostLayout.SINGLE_TOP) {
            dismissPresentation()
            return
        }

        val display = findSecondaryDisplay()
        if (display == null) {
            dismissPresentation()
            return
        }

        val existing = presentation
        if (existing != null && existing.display.displayId == display.displayId) {
            if (!existing.isShowing) existing.resumeAfterHide()
            return
        }
        dismissPresentation()

        val created = DuoPresentation(
            context = this,
            display = display,
            onBack = {
                runOnUiThread { handleSystemBack() }
            },
            onKeyEvent = { event ->
                if (handleGlobalKey(event)) {
                    true
                } else if (shellOwnsInput()) {
                    false
                } else {
                    when (currentStage()) {
                        Stage.LOGIN -> handleLoginKey(Stage.LOGIN, event)
                        Stage.HOME -> when (route) {
                            AppRoute.Settings -> handleSettingsKey(event)
                            AppRoute.Account -> handleAccountKey(event)
                            AppRoute.Files -> handleFilesKey(event)
                            AppRoute.Devices -> handleDevicesKey(event)
                            AppRoute.Home -> when {
                                sessionController?.videoTrack != null -> handleStreamingKey(event)
                                else -> handleHomeKey(event)
                            }
                        }

                        else -> false
                    }
                }
            },
            onGenericMotionEvent = { event ->
                if (handleStreamingMotion(event)) true else handleShellStick(event)
            },
            normalizeKey = ::normalizeEvent,
        ) {
            DuoRemoteTheme(
                theme = duoSettings.theme,
                focusRingStyle = duoSettings.focusRingStyle,
                hapticFeedback = duoSettings.hapticFeedback,
                soundFeedback = duoSettings.soundFeedback,
                gamepadStyle = duoSettings.gamepadStyle,
            ) {
                Box(Modifier.fillMaxSize()) {
                    // While booting, compose only the cheap cover. The full shell is heavy and
                    // would otherwise share the main thread with the Activity's first frame,
                    // delaying the top screen exactly when the user wants it to appear.
                    if (bootCover) {
                        BootCover()
                    } else {
                        PresentationContent(currentStage(), host.layout)
                        if (showHelp && host.layout != HostLayout.SINGLE_TOP) {
                            GamepadHelpOverlay(onClose = { showHelp = false })
                        }
                        if (host.layout != HostLayout.SINGLE_TOP && updateOverlayOpen) {
                            UpdateOverlay(
                                viewModel = updateViewModel,
                                onClose = ::closeUpdateOverlay,
                            )
                        }
                    }
                }
            }
        }
        created.show()
        presentation = created
        updateKeepScreenOn()
    }

    /** Keeps both panels awake only while a remote video track is active. */
    private fun updateKeepScreenOn() {
        val keep = sessionController?.videoTrack != null && duoSettings.keepScreenOn
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (keep) window.addFlags(flag) else window.clearFlags(flag)
        presentation?.window?.let { panel ->
            if (keep) panel.addFlags(flag) else panel.clearFlags(flag)
        }
    }

    private fun refreshDisplays() {
        val hasSecondary = findSecondaryDisplay() != null
        if (host.hasSecondaryDisplay != hasSecondary) {
            host.hasSecondaryDisplay = hasSecondary
        }
    }

    private fun findSecondaryDisplay(): Display? {
        // Never pick the display this Activity already sits on (the bottom launcher can
        // start us there), and only treat presentation displays as the second panel.
        val ownDisplayId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.displayId
        } else {
            null
        }
        return displayManager.displays.firstOrNull { candidate ->
            candidate.displayId != Display.DEFAULT_DISPLAY &&
                candidate.displayId != ownDisplayId &&
                (candidate.flags and Display.FLAG_PRESENTATION) != 0
        }
    }

    /**
     * The new browse shell owns DPAD/A/B through Compose focus. Streaming, file
     * transfer and device management still use the legacy index handlers.
     */
    private fun shellOwnsInput(): Boolean = when (route) {
        AppRoute.Home -> sessionController?.videoTrack == null
        AppRoute.Settings, AppRoute.Account, AppRoute.Files -> true
        else -> false
    }

    /**
     * Gamepad keys may be routed to the Activity window rather than the Presentation.
     * Handle login shortcuts here as well so Y/X/A work regardless of which screen owns focus.
     * Home, settings, account and the control center share the same state objects on both hosts.
     */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(raw: KeyEvent): Boolean {
        // Normalize face buttons once, before either our own handlers or Compose see the event.
        val event = normalizeEvent(raw)
        if (hasKey && hasToken && handleGlobalKey(event)) return true
        if (hasKey && !hasToken && handleLoginKey(Stage.LOGIN, event)) return true
        // The bottom Presentation owns the UI in dual/bottom mode. If the top window happened
        // to receive the key (focus came from the launcher or a tap on the read-only pane),
        // hand it to the bottom Compose tree instead of dropping it via shellOwnsInput().
        val bottomOwnsUi = host.layout != HostLayout.SINGLE_TOP && presentation?.isShowing == true
        if (bottomOwnsUi) {
            // Streaming owns its own focus rings and toolbar state. Handle pad keys before
            // Compose's internal focus traversal can swallow them.
            if (hasKey && hasToken && route == AppRoute.Home &&
                sessionController?.videoTrack != null && !systemImeActive &&
                handleStreamingKey(event)
            ) {
                return true
            }
            run {
                // Shell pages are plain Compose clickables; Compose activates them from
                // DPAD_CENTER/Enter. Pads differ: some send BUTTON_A, some send DPAD_CENTER (the Duo
                // also synthesizes it as a ghost), so both funnel through one debounced confirm.
                if (shellOwnsInput()) {
                    if (event.keyCode == KeyEvent.KEYCODE_BUTTON_A ||
                        event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                    ) {
                        if (event.action == KeyEvent.ACTION_UP) shellConfirm()
                        return true
                    }
                }
                if (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
                    if (presentation?.dispatchToContent(event) == true) return true
                    return true
                }
                if (presentation?.dispatchToContent(event) == true) return true
            }
        }
        if (hasKey && hasToken && !shellOwnsInput()) {
            val handled = when (route) {
                AppRoute.Settings -> handleSettingsKey(event)
                AppRoute.Account -> handleAccountKey(event)
                AppRoute.Files -> handleFilesKey(event)
                AppRoute.Devices -> handleDevicesKey(event)
                AppRoute.Home -> when {
                    sessionController?.videoTrack != null -> handleStreamingKey(event)
                    else -> handleHomeKey(event)
                }
            }
            if (handled) return true
        }
        // Some pad stacks synthesize DPAD_CENTER alongside BUTTON_A; never let the ghost click
        // activate whatever Compose node happens to hold internal focus.
        if (hasKey && hasToken && event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER) return true
        return super.dispatchKeyEvent(event)
    }

    /** One confirm per 120 ms: BUTTON_A and the pad's ghost DPAD_CENTER must not both fire. */
    private fun shellConfirm() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastShellConfirmAt < 120) return
        lastShellConfirmAt = now
        presentation?.dispatchToContent(
            KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0),
        )
        presentation?.dispatchToContent(
            KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0),
        )
    }

    /**
     * The OS does not turn analog sticks into D-pad keys, so the shell would ignore the left
     * stick even though the help overlay promises it. Translate the left stick into focus
     * moves with an initial delay and repeat while held. Streaming keeps the stick for the
     * remote host, so this only runs while the browse shell owns input.
     */
    private fun handleShellStick(event: MotionEvent): Boolean {
        if (!hasKey || !hasToken || showHelp || !shellOwnsInput()) return false
        if (event.source and InputDevice.SOURCE_JOYSTICK == 0 &&
            event.source and InputDevice.SOURCE_GAMEPAD == 0
        ) {
            return false
        }
        val x = event.getAxisValue(MotionEvent.AXIS_X)
        val y = event.getAxisValue(MotionEvent.AXIS_Y)
        val deadzone = 0.55f
        val horizontal = kotlin.math.abs(x) >= kotlin.math.abs(y)
        val direction = when {
            horizontal && x > deadzone -> KeyEvent.KEYCODE_DPAD_RIGHT
            horizontal && x < -deadzone -> KeyEvent.KEYCODE_DPAD_LEFT
            !horizontal && y > deadzone -> KeyEvent.KEYCODE_DPAD_DOWN
            !horizontal && y < -deadzone -> KeyEvent.KEYCODE_DPAD_UP
            else -> 0
        }
        if (direction == 0) {
            stopShellStick()
            return false
        }
        if (direction != shellStickDirection) {
            shellStickDirection = direction
            shellStickRepeat?.let(shellStickHandler::removeCallbacks)
            dispatchShellNavigation(direction)
            val repeat = object : Runnable {
                override fun run() {
                    if (shellStickDirection != direction ||
                        !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        stopShellStick()
                        return
                    }
                    dispatchShellNavigation(direction)
                    shellStickHandler.postDelayed(this, 220)
                }
            }
            shellStickRepeat = repeat
            shellStickHandler.postDelayed(repeat, 500)
        }
        return true
    }

    private fun stopShellStick() {
        shellStickDirection = 0
        shellStickRepeat?.let(shellStickHandler::removeCallbacks)
        shellStickRepeat = null
    }

    @SuppressLint("RestrictedApi")
    private fun dispatchShellNavigation(keyCode: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
        if (host.layout != HostLayout.SINGLE_TOP && presentation?.isShowing == true) {
            presentation?.dispatchToContent(down)
            presentation?.dispatchToContent(up)
        } else {
            window.decorView.dispatchKeyEvent(down)
            window.decorView.dispatchKeyEvent(up)
        }
    }

    private fun normalizeEvent(event: KeyEvent): KeyEvent {
        val mapped = inputRouter.normalizeFaceKey(event.keyCode)
        if (mapped == event.keyCode) return event
        return KeyEvent(event.downTime, event.eventTime, event.action, mapped, event.repeatCount)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (hasKey && hasToken && handleStreamingMotion(event)) return true
        if (handleShellStick(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    private fun handleGlobalKey(event: KeyEvent): Boolean {
        if (showHelp) {
            if (event.action == KeyEvent.ACTION_UP && event.keyCode in setOf(
                    KeyEvent.KEYCODE_BUTTON_A,
                    KeyEvent.KEYCODE_BUTTON_B,
                    KeyEvent.KEYCODE_BUTTON_START,
                    KeyEvent.KEYCODE_BACK,
                    KeyEvent.KEYCODE_ESCAPE,
                )
            ) {
                showHelp = false
            }
            return isPadKey(event.keyCode) ||
                event.keyCode == KeyEvent.KEYCODE_BACK ||
                event.keyCode == KeyEvent.KEYCODE_ESCAPE ||
                event.keyCode == KeyEvent.KEYCODE_ENTER ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER
        }
        if (!updateOverlayOpen &&
            event.action == KeyEvent.ACTION_UP &&
            event.keyCode == KeyEvent.KEYCODE_BUTTON_START
        ) {
            val passthroughOwnsStart = route == AppRoute.Home &&
                sessionController?.videoTrack != null &&
                (effectiveGamepadPassthrough || gamepadEmulationActive) &&
                !streamingUi.localMenu &&
                !streamingUi.superScreenOpen &&
                !streamingUi.screenPanelOpen &&
                !systemImeActive
            if (!passthroughOwnsStart) {
                showHelp = true
                return true
            }
        }
        return false
    }

    /**
     * The lower screen is touch-only on the stream page: every pad press is forwarded to the
     * remote host and never drives local menus or focus rings.
     */
    private fun handleStreamingKey(event: KeyEvent): Boolean {
        if (sessionController?.videoTrack == null) return false
        if (effectiveGamepadPassthrough || gamepadEmulationActive) {
            return sessionController?.handleGamepadKey(event.keyCode, event.action) == true
        }
        return false
    }

    private fun handleStreamingMotion(event: MotionEvent): Boolean {
        if (route != AppRoute.Home) return false
        if (sessionController?.videoTrack == null) return false
        if (!effectiveGamepadPassthrough && !gamepadEmulationActive) return false
        if (streamingUi.localMenu || streamingUi.superScreenOpen || streamingUi.screenPanelOpen || systemImeActive) return false
        return sessionController?.handleGamepadMotion(event) == true
    }

    private fun isPadKey(code: Int): Boolean =
        GamepadMapper.controlForKey(code) != null ||
            code == KeyEvent.KEYCODE_BUTTON_L2 ||
            code == KeyEvent.KEYCODE_BUTTON_R2

    /** Keys the file page/local picker consume itself; Compose must not scroll or focus on them. */
    private fun isFilesPadKey(code: Int): Boolean =
        isPadKey(code) ||
            code == KeyEvent.KEYCODE_DPAD_CENTER ||
            code == KeyEvent.KEYCODE_ENTER ||
            code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            code == KeyEvent.KEYCODE_BACK

    private fun copyStreamDiagnostics() {
        val client = sessionController ?: return
        val stats = client.stats
        val settings = memberState.effective(duoSettings)
        val text = buildString {
            appendLine("UUYC-Duo 串流诊断")
            appendLine("设备：${activeDeviceName ?: "—"}")
            appendLine("画面：${if (stats.width > 0) "${stats.width}×${stats.height}" else "${settings.resolution}"}")
            appendLine("帧率：${String.format(Locale.US, "%.0f", stats.fps)} FPS")
            appendLine("码率：${String.format(Locale.US, "%.1f", stats.bitrateMbps)} Mbps")
            appendLine("延迟：${String.format(Locale.US, "%.0f", stats.rttMs)} ms")
            appendLine("丢包：${stats.packetsLost} pkts")
            appendLine("丢帧：${stats.droppedFrames}")
            appendLine("首帧：${if (stats.firstFrameMs >= 0) "${stats.firstFrameMs} ms" else "—"}")
            appendLine("编码：${stats.codec?.removePrefix("video/") ?: "H.264"}")
            appendLine("会话：${stats.elapsedSeconds} s")
            appendLine("输入：${if (duoSettings.viewOnly) "仅观看" else if (duoSettings.gamepadPassthrough) "直通电脑" else "本地操作"}")
        }
        runCatching {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("UUYC-Duo 诊断", text))
            Toast.makeText(this, "诊断信息已复制", Toast.LENGTH_SHORT).show()
            streamingUi.logEvent("已复制诊断信息")
        }
    }

    private fun handleHomeKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_UP) return false
        val code = event.keyCode
        val devicesCount = devices.size

        if (code == KeyEvent.KEYCODE_BUTTON_B) {
            if (homeUi.focus == HomeFocus.ACTIONS && devicesCount > 0) {
                homeUi.toList()
            } else {
                handleBack()
            }
            return true
        }

        // Positions stay fixed like BiliDuo: left = action/refresh, top = account.
        if (code == KeyEvent.KEYCODE_BUTTON_X) {
            refreshDevices()
            return true
        }

        if (code == KeyEvent.KEYCODE_BUTTON_Y) {
            openAccount()
            return true
        }

        if (code == KeyEvent.KEYCODE_BUTTON_SELECT) {
            openDeviceManage()
            return true
        }

        if (code == KeyEvent.KEYCODE_BUTTON_A) {
            if (homeUi.focus == HomeFocus.ACTIONS) {
                activateHomeAction(homeUi.actionIndex)
            } else {
                selectedDevice()?.let(::connectSession)
            }
            return true
        }

        return when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (homeUi.focus == HomeFocus.ACTIONS) {
                    homeUi.toList()
                } else {
                    moveHomeSelection(-1)
                }
                true
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (homeUi.focus == HomeFocus.ACTIONS) {
                    true
                } else if (devicesCount == 0 || selectedIndex() >= devicesCount - 1) {
                    homeUi.toActions()
                    true
                } else {
                    moveHomeSelection(1)
                    true
                }
            }

            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (homeUi.focus == HomeFocus.ACTIONS) {
                    homeUi.moveAction(-1)
                    true
                } else {
                    false
                }
            }

            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (homeUi.focus == HomeFocus.ACTIONS) {
                    homeUi.moveAction(1)
                    true
                } else {
                    false
                }
            }

            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> true

            else -> false
        }
    }

    private fun activateHomeAction(index: Int) {
        when (index) {
            0 -> selectedDevice()?.let(::connectSession)
            1 -> openPreferences()
            2 -> openSettings()
            3 -> openAccount()
        }
    }

    private fun handleAccountKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_UP) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                moveAccountSelection(-1)
                true
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                moveAccountSelection(1)
                true
            }

            KeyEvent.KEYCODE_BUTTON_A -> {
                activateAccount()
                true
            }

            KeyEvent.KEYCODE_BUTTON_B -> {
                if (accountConfirmLogout) {
                    accountConfirmLogout = false
                } else {
                    closeAccount()
                }
                true
            }

            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> true

            else -> false
        }
    }

    private fun handleSettingsKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_UP) return false
        if (settingsUi.confirmReset) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                -> {
                    settingsUi.toggleConfirm()
                    true
                }

                KeyEvent.KEYCODE_BUTTON_A -> {
                    if (settingsUi.confirmSelection == 1) {
                        settingsUi.confirmReset = false
                        updateSettings(DuoSettings())
                    } else {
                        settingsUi.confirmReset = false
                    }
                    true
                }

                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> {
                    settingsUi.confirmReset = false
                    true
                }

                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> true

                else -> false
            }
        }
        val rows = settingsRows(
            settingsUi.category,
            duoSettings,
            ::updateSettings,
            onRestoreDefaults = {
                settingsUi.confirmReset = true
                settingsUi.confirmSelection = 0
            },
        )
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                settingsUi.moveCategory(-1)
                true
            }

            KeyEvent.KEYCODE_BUTTON_R1 -> {
                settingsUi.moveCategory(1)
                true
            }

            KeyEvent.KEYCODE_DPAD_UP -> {
                settingsUi.moveRow(-1, rows.size)
                true
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                settingsUi.moveRow(1, rows.size)
                true
            }

            KeyEvent.KEYCODE_DPAD_LEFT -> {
                rows.getOrNull(settingsUi.rowIndex)?.adjust?.invoke(-1)
                true
            }

            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                rows.getOrNull(settingsUi.rowIndex)?.adjust?.invoke(1)
                true
            }

            KeyEvent.KEYCODE_BUTTON_A -> {
                rows.getOrNull(settingsUi.rowIndex)?.action?.invoke()
                true
            }

            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> {
                closeSettings()
                true
            }

            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> true

            else -> false
        }
    }

    private fun handleFilesKey(event: KeyEvent): Boolean {
        if (localFilesUi.visible) return handleLocalPickerKey(event)
        val client = sessionController ?: return false
        if (event.action != KeyEvent.ACTION_UP) return isPadKey(event.keyCode)
        if (filesUi.pathEditorOpen) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_DPAD_CENTER,
                -> {
                    confirmFilePath()
                    true
                }

                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> {
                    filesUi.closePathEditor()
                    true
                }

                else -> false
            }
        }
        filesUi.error = null
        val parent = client.fileState.parentPath()
        val entries = client.fileState.entries
        val selected = entries.getOrNull(filesUi.index)
        val railItems = filesRailItems(client.fileState.drives)

        fun openRemote(path: String) {
            filesUi.clearPendingBackSelection()
            filesUi.select(0)
            client.listFiles(path)
        }

        fun downloadSelected() {
            when {
                filesUi.markedEntries.isNotEmpty() -> openLocalDownload(filesUi.markedEntries)
                selected == null -> filesUi.error = "请选择一个文件"
                selected.isDirectory -> openLocalFolderDownload(selected)
                else -> openLocalDownload(listOf(selected))
            }
        }

        fun toggleMark() {
            when {
                selected == null -> filesUi.error = "请选择一个文件"
                selected.isDirectory -> filesUi.error = "只能多选文件"
                else -> filesUi.toggleMarked(selected)
            }
        }

        fun runRail(item: FilesRailItem) {
            when (item) {
                is FilesRailItem.Drive -> openRemote(item.path)
                FilesRailItem.Local -> openLocalUpload()
                FilesRailItem.Path -> filesUi.openPathEditor(client.fileState.path)
            }
        }

        fun switchTab(tab: FilesTab) {
            filesUi.tab = tab
            filesUi.tabCursor = if (tab == FilesTab.BROWSE) 0 else 1
            filesUi.actionIndex = 0
            if (tab == FilesTab.QUEUE) filesUi.queueIndex = 0
        }

        fun actionCount(): Int = if (filesUi.tab == FilesTab.QUEUE) {
            if (client.fileState.transfer == null) 0 else 2
        } else {
            filesDetailActions(selected).size
        }

        fun runAction(index: Int) {
            if (filesUi.tab == FilesTab.QUEUE) {
                when (index) {
                    0 -> openTransferRecord()
                    1 -> deleteTransferRecord()
                }
                return
            }
            when (filesDetailActions(selected).getOrNull(index)) {
                FilesDetailAction.OPEN -> when {
                    selected == null -> client.listFiles(client.fileState.path)
                    selected.isDirectory -> openRemote(
                        selected.fullPath.ifBlank {
                            FileTransferState.childOf(client.fileState.path, selected.name)
                        },
                    )

                    else -> Unit
                }

                FilesDetailAction.DOWNLOAD -> downloadSelected()
                FilesDetailAction.MARK -> toggleMark()
                FilesDetailAction.UPLOAD -> openLocalUpload()
                null -> Unit
            }
        }

        fun refreshCurrent() {
            filesUi.clearPendingBackSelection()
            client.listFiles(client.fileState.path)
            filesUi.select(0)
        }

        // Multi-select is the only action that keeps its own button; everything else runs with
        // confirm from the focus ring. L1/R1 remain optional accelerators for the tab row.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_X &&
            filesUi.tab == FilesTab.BROWSE &&
            filesUi.region == FilesRegion.LIST
        ) {
            toggleMark()
            return true
        }

        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1 ||
            event.keyCode == KeyEvent.KEYCODE_BUTTON_R1
        ) {
            switchTab(if (filesUi.tab == FilesTab.BROWSE) FilesTab.QUEUE else FilesTab.BROWSE)
            filesUi.region = FilesRegion.TABS
            return true
        }

        fun isConfirm(key: Int): Boolean = key == KeyEvent.KEYCODE_BUTTON_A ||
            key == KeyEvent.KEYCODE_DPAD_CENTER ||
            key == KeyEvent.KEYCODE_ENTER ||
            key == KeyEvent.KEYCODE_NUMPAD_ENTER

        fun isBack(key: Int): Boolean = key == KeyEvent.KEYCODE_BUTTON_B ||
            key == KeyEvent.KEYCODE_BACK

        when (filesUi.region) {
            FilesRegion.RAIL -> when {
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                    filesUi.clampRail(client.fileState.drives)
                    filesUi.moveRail(-1, client.fileState.drives)
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    filesUi.clampRail(client.fileState.drives)
                    filesUi.moveRail(1, client.fileState.drives)
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    filesUi.region = FilesRegion.LIST
                    true
                }

                isConfirm(event.keyCode) -> {
                    filesUi.clampRail(client.fileState.drives)
                    runRail(railItems[filesUi.railIndex])
                    true
                }

                isBack(event.keyCode) -> {
                    goToParentWithSelection()
                    true
                }

                else -> isPadKey(event.keyCode)
            }

            FilesRegion.TABS -> when {
                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                    filesUi.moveTabCursor(-1)
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    filesUi.moveTabCursor(1)
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    filesUi.region = FilesRegion.PATH
                    true
                }

                isConfirm(event.keyCode) -> {
                    when (filesUi.tabCursor) {
                        0 -> switchTab(FilesTab.BROWSE)
                        1 -> switchTab(FilesTab.QUEUE)
                        else -> refreshCurrent()
                    }
                    true
                }

                isBack(event.keyCode) -> {
                    filesUi.region = FilesRegion.LIST
                    true
                }

                else -> isPadKey(event.keyCode)
            }

            FilesRegion.PATH -> when {
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                    filesUi.region = FilesRegion.TABS
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    filesUi.region = FilesRegion.LIST
                    true
                }

                isConfirm(event.keyCode) -> {
                    filesUi.openPathEditor(client.fileState.path)
                    true
                }

                isBack(event.keyCode) -> {
                    filesUi.region = FilesRegion.LIST
                    true
                }

                else -> isPadKey(event.keyCode)
            }

            FilesRegion.LIST -> when {
                filesUi.tab == FilesTab.QUEUE -> when {
                    event.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                        filesUi.region = FilesRegion.PATH
                        true
                    }

                    event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> true
                    event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                        filesUi.region = FilesRegion.RAIL
                        true
                    }

                    event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (actionCount() > 0) {
                            filesUi.actionIndex = 0
                            filesUi.region = FilesRegion.ACTIONS
                        }
                        true
                    }

                    isConfirm(event.keyCode) -> {
                        if (client.fileState.transfer != null) openTransferRecord()
                        true
                    }

                    isBack(event.keyCode) -> {
                        switchTab(FilesTab.BROWSE)
                        filesUi.region = FilesRegion.LIST
                        true
                    }

                    else -> isPadKey(event.keyCode)
                }

                else -> when {
                    event.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                        if (filesUi.index > 0) filesUi.index -= 1
                        else filesUi.region = FilesRegion.PATH
                        true
                    }

                    event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (filesUi.index < entries.lastIndex) filesUi.index += 1
                        true
                    }

                    event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                        filesUi.region = FilesRegion.RAIL
                        true
                    }

                    event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (actionCount() > 0) {
                            filesUi.actionIndex = 0
                            filesUi.region = FilesRegion.ACTIONS
                        }
                        true
                    }

                    isConfirm(event.keyCode) -> {
                        when {
                            selected == null -> filesUi.error = "请选择一个文件"
                            selected.isDirectory -> openRemote(
                                selected.fullPath.ifBlank {
                                    FileTransferState.childOf(client.fileState.path, selected.name)
                                },
                            )

                            else -> {
                                filesUi.actionIndex = 0
                                filesUi.region = FilesRegion.ACTIONS
                            }
                        }
                        true
                    }

                    isBack(event.keyCode) -> {
                        goToParentWithSelection()
                        true
                    }

                    else -> isPadKey(event.keyCode)
                }
            }

            FilesRegion.ACTIONS -> when {
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                    filesUi.clampAction(actionCount())
                    filesUi.moveAction(-1, actionCount())
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    filesUi.clampAction(actionCount())
                    filesUi.moveAction(1, actionCount())
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                    filesUi.region = FilesRegion.LIST
                    true
                }

                isConfirm(event.keyCode) -> {
                    filesUi.clampAction(actionCount())
                    runAction(filesUi.actionIndex)
                    true
                }

                isBack(event.keyCode) -> {
                    filesUi.region = FilesRegion.LIST
                    true
                }

                else -> isPadKey(event.keyCode)
            }
        }

        return isPadKey(event.keyCode)
    }

    private fun confirmFilePath() {
        val client = sessionController ?: return
        val target = normalizeRemotePath(filesUi.pathDraft.text, client.fileState.path)
        if (target == null) {
            filesUi.error = "请输入路径"
            return
        }
        filesUi.error = null
        filesUi.closePathEditor()
        filesUi.clearPendingBackSelection()
        client.listFiles(target)
        filesUi.select(0)
    }

    private fun handleLocalPickerKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_UP) return isPadKey(event.keyCode)
        localFilesUi.reportError(null)
        if (localFilesUi.permissionPrompt) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                -> {
                    requestLocalPermission()
                    true
                }

                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> {
                    localFilesUi.close()
                    true
                }

                else -> isPadKey(event.keyCode)
            }
        }

        val roots = localFilesUi.volumes
        val currentRootIndex = roots.indexOfFirst { it.id == localFilesUi.current?.volumeId }
            .coerceAtLeast(0)

        fun activateRoot(index: Int) {
            if (roots.isEmpty()) return
            val safe = index.coerceIn(0, roots.lastIndex)
            localFilesUi.region = LocalPickerRegion.RAIL
            localFilesUi.railIndex = safe
            selectLocalRoot(roots[safe])
        }

        fun primaryAction() {
            val entry = localFilesUi.selected
            if (localFilesUi.mode == LocalPickerMode.UPLOAD &&
                localFilesUi.markedEntries.isEmpty() &&
                entry?.isDirectory == true
            ) {
                uploadLocalFolder(entry)
            } else {
                confirmLocalPicker()
            }
        }

        fun actionCount(): Int = when {
            localFilesUi.mode == LocalPickerMode.DOWNLOAD -> 1
            localFilesUi.selected == null -> 0
            else -> 2
        }

        fun runAction(index: Int) {
            if (localFilesUi.mode == LocalPickerMode.DOWNLOAD) {
                confirmLocalPicker()
                return
            }
            val entry = localFilesUi.selected ?: return
            if (entry.isDirectory) {
                if (index == 0) openLocalEntry(entry) else uploadLocalFolder(entry)
            } else {
                if (index == 0) localFilesUi.toggleMarked(entry) else primaryAction()
            }
        }

        fun isConfirm(key: Int): Boolean = key == KeyEvent.KEYCODE_BUTTON_A ||
            key == KeyEvent.KEYCODE_DPAD_CENTER ||
            key == KeyEvent.KEYCODE_ENTER

        fun isBack(key: Int): Boolean = key == KeyEvent.KEYCODE_BUTTON_B ||
            key == KeyEvent.KEYCODE_BACK

        // Multi-select is the only function with its own button; everything else uses the ring.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_X &&
            localFilesUi.mode == LocalPickerMode.UPLOAD &&
            localFilesUi.region == LocalPickerRegion.LIST
        ) {
            val entry = localFilesUi.selected
            if (entry != null && !entry.isDirectory) localFilesUi.toggleMarked(entry)
            return true
        }

        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1 ||
            event.keyCode == KeyEvent.KEYCODE_BUTTON_R1
        ) {
            if (roots.isNotEmpty()) {
                val step = if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1) -1 else 1
                activateRoot((currentRootIndex + step + roots.size) % roots.size)
            }
            return true
        }

        return when (localFilesUi.region) {
            LocalPickerRegion.RAIL -> when {
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                    localFilesUi.clampRail(roots.size)
                    localFilesUi.moveRail(-1, roots.size)
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    localFilesUi.clampRail(roots.size)
                    localFilesUi.moveRail(1, roots.size)
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    localFilesUi.region = LocalPickerRegion.LIST
                    true
                }

                isConfirm(event.keyCode) -> {
                    localFilesUi.clampRail(roots.size)
                    activateRoot(localFilesUi.railIndex)
                    true
                }

                isBack(event.keyCode) -> {
                    localFilesUi.close()
                    true
                }

                else -> isPadKey(event.keyCode)
            }

            LocalPickerRegion.PATH -> when {
                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    localFilesUi.region = LocalPickerRegion.LIST
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                    localFilesUi.region = LocalPickerRegion.RAIL
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (actionCount() > 0) {
                        localFilesUi.actionIndex = 0
                        localFilesUi.region = LocalPickerRegion.ACTIONS
                    }
                    true
                }

                isConfirm(event.keyCode) -> {
                    refreshLocal()
                    true
                }

                isBack(event.keyCode) -> {
                    localFilesUi.region = LocalPickerRegion.LIST
                    true
                }

                else -> isPadKey(event.keyCode)
            }

            LocalPickerRegion.LIST -> when {
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                    if (localFilesUi.index > 0) localFilesUi.select(localFilesUi.index - 1)
                    else localFilesUi.region = LocalPickerRegion.PATH
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (localFilesUi.index < localFilesUi.entries.lastIndex) {
                        localFilesUi.select(localFilesUi.index + 1)
                    }
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                    localFilesUi.region = LocalPickerRegion.RAIL
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (actionCount() > 0) {
                        localFilesUi.actionIndex = 0
                        localFilesUi.region = LocalPickerRegion.ACTIONS
                    }
                    true
                }

                isConfirm(event.keyCode) -> {
                    val entry = localFilesUi.selected
                    when {
                        entry?.isDirectory == true -> openLocalEntry(entry)
                        entry != null -> {
                            localFilesUi.actionIndex = 0
                            localFilesUi.region = LocalPickerRegion.ACTIONS
                        }
                    }
                    true
                }

                isBack(event.keyCode) -> {
                    localBack()
                    true
                }

                else -> isPadKey(event.keyCode)
            }

            LocalPickerRegion.ACTIONS -> when {
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                    localFilesUi.clampAction(actionCount())
                    localFilesUi.moveAction(-1, actionCount())
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    localFilesUi.clampAction(actionCount())
                    localFilesUi.moveAction(1, actionCount())
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                    localFilesUi.region = LocalPickerRegion.LIST
                    true
                }

                isConfirm(event.keyCode) -> {
                    localFilesUi.clampAction(actionCount())
                    runAction(localFilesUi.actionIndex)
                    true
                }

                isBack(event.keyCode) -> {
                    localFilesUi.region = LocalPickerRegion.LIST
                    true
                }

                else -> isPadKey(event.keyCode)
            }
        }
    }

    private fun selectedDevice(): DemoDevice? =
        devices.firstOrNull { it.id == selectedId.value } ?: devices.firstOrNull()

    private fun selectedIndex(): Int {
        val index = devices.indexOfFirst { it.id == selectedId.value }
        return if (index < 0) 0 else index
    }

    private fun moveHomeSelection(delta: Int) {
        if (devices.isEmpty()) return
        val current = selectedIndex()
        val next = (current + delta).coerceIn(0, devices.lastIndex)
        selectedId.value = devices[next].id
    }

    private fun handleLoginKey(stage: Stage, event: KeyEvent): Boolean {
        val controller = loginController ?: return false
        if (stage != Stage.LOGIN || event.action != KeyEvent.ACTION_UP) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (controller.editing) return false
                controller.moveFocus(-1)
                true
            }

            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (controller.editing) return false
                controller.moveFocus(1)
                true
            }

            // Refresh is the left (action) hint; SMS/QR toggle is the top (secondary) hint.
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (controller.mode == LoginMode.QR) controller.refreshQr()
                true
            }

            KeyEvent.KEYCODE_BUTTON_Y -> {
                controller.toggleMode()
                true
            }

            KeyEvent.KEYCODE_BUTTON_A -> {
                if (!controller.activateFocused()) handleLoginBack()
                true
            }

            KeyEvent.KEYCODE_BUTTON_B -> {
                handleLoginBack()
                true
            }

            // Some gamepad stacks also synthesize DPAD_CENTER for the A button.
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> true

            else -> false
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val client = sessionController ?: return
        if (client.videoTrack == null || !duoSettings.pipOnBackground) return
        if (host.layout != HostLayout.SINGLE_TOP || route != AppRoute.Home) return
        if (isInPictureInPictureMode) return
        runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build(),
            )
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode = isInPictureInPictureMode
    }

    override fun onDestroy() {
        displayManager.unregisterDisplayListener(displayListener)
        loginController?.dispose()
        sessionController?.disconnect()
        dismissPresentation()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (updateOverlayOpen) {
            updateViewModel.resumeAfterPermission()
        }
        if (localFilesUi.visible && localFilesUi.permissionPrompt) {
            if (LocalFileAccess.hasAllFilesAccess(this)) {
                showLocalVolumes()
            } else {
                localFilesUi.showPermissionPrompt("未授予所有文件访问权限")
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Returning to the app restores audio and the same input-suppression state the overlays
        // expect; leaving onStop below keeps a live session but stops remote input.
        sessionController?.setAudioPlayout(duoSettings.audio && !streamingUi.muted)
        sessionController?.setInputSuppressed(
            streamingUi.localMenu ||
                streamingUi.streamSettingsOpen ||
                streamingUi.superScreenOpen ||
                streamingUi.screenPanelOpen ||
                systemImeActive ||
                route != AppRoute.Home ||
                showHelp,
        )
        // Create or re-show the bottom window before the first frame. BiliDuo creates its
        // Presentation from onStart for the same reason: waiting for the first composition
        // made the bottom panel visibly lag behind the top one.
        if (!isInPictureInPictureMode) {
            syncPresentation()
        }
        if (hasToken) {
            api?.let { client ->
                lifecycleScope.launch { loadAccountInfo(client) }
            }
        }
    }

    override fun onStop() {
        // Keep the signaling/RTC session alive in the background, but never leave a remote
        // gamepad button or held key down, and silence remote audio while hidden. Picture-in-
        // picture keeps watching, so audio stays on in that mode.
        sessionController?.setInputSuppressed(true)
        if (!isInPictureInPictureMode) {
            sessionController?.setAudioPlayout(false)
            // Dual mode: the bottom panel is just a window owned by this Activity. Hide it
            // instead of leaving a frozen last frame behind the launcher.
            if (host.layout == HostLayout.DUAL) {
                runCatching { presentation?.hide() }
            }
        }
        super.onStop()
    }
}

@Composable
private fun BootCover(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_brand_icon),
            contentDescription = null,
            modifier = Modifier.size(112.dp),
        )
    }
}

@Composable
private fun LoadingScreen(message: String) {
    val colors = LocalDuoColors.current
    Box(
        Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp)
            Text(
                message,
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
    }
}
