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
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Rational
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
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.toArgb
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
import com.sour.duoremote.session.FileTransferState
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.session.StreamStats
import com.sour.duoremote.session.SessionStage
import com.sour.duoremote.session.QueueTaskStatus
import com.sour.duoremote.session.TransferDirection
import com.sour.duoremote.session.TransferHistoryItem
import com.sour.duoremote.session.TransferHistoryStatus
import com.sour.duoremote.session.TransferItemType
import com.sour.duoremote.session.TransferKind
import com.sour.duoremote.session.TransferStatus
import com.sour.duoremote.session.TransferTask
import com.sour.duoremote.ui.AppRoute
import com.sour.duoremote.ui.components.GamepadHelpOverlay
import com.sour.duoremote.ui.components.GamepadStylePromptOverlay
import com.sour.duoremote.ui.devices.DeviceManageAction
import com.sour.duoremote.ui.devices.DeviceManageUiState
import com.sour.duoremote.ui.files.FileTransferFlowScreen
import com.sour.duoremote.ui.files.FileTransferTopOverview
import com.sour.duoremote.ui.files.FilesHistoryFilter
import com.sour.duoremote.ui.files.FilesQueueTab
import com.sour.duoremote.ui.files.FilesScreenPage
import com.sour.duoremote.ui.files.FilesUiState
import com.sour.duoremote.ui.files.LocalEntry
import com.sour.duoremote.ui.files.LocalFileAccess
import com.sour.duoremote.ui.files.LocalFilesUiState
import com.sour.duoremote.ui.files.LocalLocation
import com.sour.duoremote.ui.files.LocalPickerMode
import com.sour.duoremote.ui.files.LocalVolume
import com.sour.duoremote.ui.files.LocalVolumeKind
import com.sour.duoremote.ui.files.normalizeRemotePath
import com.sour.duoremote.ui.files.pathLeafName
import com.sour.duoremote.ui.home.BlackHost
import com.sour.duoremote.ui.home.DemoDevice
import com.sour.duoremote.ui.home.DemoDevices
import com.sour.duoremote.ui.home.DeviceSort
import com.sour.duoremote.ui.home.sortDevices
import com.sour.duoremote.ui.home.EmptyDevice
import com.sour.duoremote.ui.host.DuoPresentation
import com.sour.duoremote.ui.host.HostCoordinator
import com.sour.duoremote.ui.host.HostLayout
import com.sour.duoremote.ui.host.ScreenMode
import com.sour.duoremote.ui.host.SingleHost
import com.sour.duoremote.ui.input.GamepadMapper
import com.sour.duoremote.ui.input.GamepadMode
import com.sour.duoremote.ui.input.GamepadStyle
import com.sour.duoremote.ui.input.InputRouter
import com.sour.duoremote.ui.screens.keysetup.KeySetupBottomPane
import com.sour.duoremote.ui.screens.keysetup.KeySetupController
import com.sour.duoremote.ui.screens.keysetup.KeySetupScreen
import com.sour.duoremote.ui.screens.keysetup.KeySetupTopPane
import com.sour.duoremote.ui.screens.login.LoginBottomPane
import com.sour.duoremote.ui.screens.login.LoginController
import com.sour.duoremote.ui.screens.login.LoginMode
import com.sour.duoremote.ui.screens.login.LoginNav
import com.sour.duoremote.ui.screens.login.LoginSingleScreen
import com.sour.duoremote.ui.screens.login.LoginTopPane
import com.sour.duoremote.ui.settings.SettingsCategory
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
import com.sour.duoremote.ui.luma.DarkLumaPalette
import com.sour.duoremote.ui.luma.DuoKeys
import com.sour.duoremote.ui.luma.LightLumaPalette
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
import java.util.Locale

class MainActivity : ComponentActivity() {

    private enum class Stage { KEY_SETUP, LOGIN, HOME }

    private val host = HostCoordinator()
    private val inputRouter = InputRouter()
    private val streamingUi = StreamingUiState()
    private val filesUi = FilesUiState()
    private val updateViewModel: UpdateViewModel by viewModels()
    private var updateOverlayOpen by mutableStateOf(false)
    private var autoUpdateChecked = false

    private val systemImeActive: Boolean
        get() = streamingUi.tab == ToolTab.INPUT && streamingUi.kbMode == KbMode.SYSTEM
    private val localFilesUi = LocalFilesUiState()
    private val deviceManage = DeviceManageUiState()
    private var deviceManageOpen by mutableStateOf(false)
    /** Device id waiting for a session so the file page can open automatically. */
    private var pendingFilesDeviceId by mutableStateOf<String?>(null)
    /** Device id waiting for a temporary control session to send shutdown. */
    private var pendingShutdownDeviceId by mutableStateOf<String?>(null)
    /** Incremented on resume so the home device list refreshes without waiting for the poll. */
    private var resumeTick by mutableStateOf(0)
    /** True while the session was opened only for the file page; closing it disconnects. */
    private var fileOnlySession = false
    private val selectedId = mutableStateOf("")
    private var duoSettings by mutableStateOf(DuoSettings())
    private var settingsLoaded by mutableStateOf(false)
    /** 0 = Xbox, 1 = Retro, 2 = skip (keep current style). */
    private var gamepadPromptIndex by mutableStateOf(0)
    private var promptStickDirection = 0
    private var promptStickAt = 0L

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
    private val gamepadStylePromptVisible: Boolean
        get() = settingsLoaded &&
            !duoSettings.gamepadStyleChosen &&
            !shellPreview &&
            !updateTestPreview &&
            !pipMode
    private var api by mutableStateOf<UuApiClient?>(null)
    private var loginController by mutableStateOf<LoginController?>(null)
    private var keySetupController by mutableStateOf<KeySetupController?>(null)
    private var sessionController by mutableStateOf<SessionController?>(null)
    private var activeDeviceId by mutableStateOf<String?>(null)
    private var activeDeviceName by mutableStateOf<String?>(null)
    private var route by mutableStateOf<AppRoute>(AppRoute.Home)
    private var settingsReturnRoute by mutableStateOf<AppRoute>(AppRoute.Home)
    private var showHelp by mutableStateOf(false)
    private var pipMode by mutableStateOf(false)
    private var accountName by mutableStateOf("本机账号")
    private var memberState by mutableStateOf(MemberState())
    private var settingsTop by mutableStateOf(
        DuoSettingsTop("画面", "画质、帧率与缩放", emptyList()),
    )
    private var settingsInitialCategory by mutableStateOf<SettingsCategory?>(null)
    private var shellNotice by mutableStateOf<String?>(null)
    private var vipRecovered by mutableStateOf(false)
    private var sessionExpired by mutableStateOf(false)
    private var lastShellConfirmAt = 0L
    private var shellStickDirection = 0
    private var shellStickRepeat: Runnable? = null
    private val shellStickHandler = Handler(Looper.getMainLooper())
    private var devices by mutableStateOf<List<DemoDevice>>(emptyList())
    private var deviceError by mutableStateOf<String?>(null)
    private var devicesLoading by mutableStateOf(false)

    /**
     * Debug builds compose the bottom shell slowly (~200ms), which used to share the main
     * thread with the top screen's first frame. The cover hides that gap in debug. Release
     * composes the shell in a few dozen milliseconds, so it shows the real UI immediately
     * instead of flashing a cover.
     */
    private var bootCover by mutableStateOf(BuildConfig.DEBUG)

    private lateinit var displayManager: DisplayManager
    private var presentation: DuoPresentation? = null

    private val gamepadMode: GamepadMode
        get() = GamepadMode.fromSettings(duoSettings.gamepadPassthrough, duoSettings.gamepadEmulation)

    /** Direct and emulated modes both consume pad input while streaming; view-only ignores it. */
    private val gamepadForwarding: Boolean
        get() = !duoSettings.viewOnly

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
        if (!hasKey) ensureKeySetupController()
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
                settingsInitialCategory = SettingsCategory.ABOUT
                route = AppRoute.Settings
            }
        }

        lifecycleScope.launch {
            settingsStore.settings.collect { saved ->
                duoSettings = saved
                if (!saved.gamepadStyleChosen) {
                    gamepadPromptIndex = if (saved.gamepadStyle == GamepadStyle.RETRO) 1 else 0
                }
                settingsLoaded = true
                streamingUi.screenInput = ScreenInputMode.fromStorage(saved.screenInput)
                if (devices.isNotEmpty()) {
                    devices = sortDevices(
                        devices,
                        DeviceSort.fromStorage(saved.deviceSort),
                        saved.recentDeviceIds,
                    )
                }
                // Debug stream preview is a single-screen harness; keep the preview
                // composable on the primary panel instead of splitting across the Duo.
                if (streamPreview) {
                    host.useSingleTop()
                } else {
                    host.screenMode = saved.screenMode
                    host.singleHost = saved.singleHost
                }
                inputRouter.style = saved.gamepadStyle
                sessionController?.configure(
                    member = memberState,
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
                    superScreenResolution = saved.superScreenResolution,
                    superScreenScale = saved.superScreenScale,
                    streamQuality = saved.quality,
                    streamBitrateMbps = saved.bitrateMbps,
                    streamFps = saved.fps,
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
            val systemDark = isSystemInDarkTheme()
            LaunchedEffect(duoSettings.theme, systemDark) {
                val dark = when (duoSettings.theme) {
                    "light" -> false
                    "system" -> systemDark
                    else -> true
                }
                applyWindowTheme(dark)
            }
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

                // Debug only: start the bottom shell once the top's first frame is in.
                // The cover stays on screen while the shell composes, so the bottom stays clean.
                LaunchedEffect(Unit) {
                    if (!bootCover) return@LaunchedEffect
                    kotlinx.coroutines.delay(16)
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
                                onCodecFallback = {
                                    updateSettings(duoSettings.copy(codec = "h264"))
                                },
                            ).also {
                                it.configure(
                                    member = memberState,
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
                                    superScreenResolution = duoSettings.superScreenResolution,
                                    superScreenScale = duoSettings.superScreenScale,
                                    streamQuality = duoSettings.quality,
                                    streamBitrateMbps = duoSettings.bitrateMbps,
                                    streamFps = duoSettings.fps,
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
                }

                LaunchedEffect(route, sessionController?.videoTrack, sessionController?.protocolReady, duoSettings.keepScreenOn) {
                    updateKeepScreenOn()
                    val fileClient = sessionController
                    if (route == AppRoute.Files &&
                        (fileClient == null || (fileClient.videoTrack == null && !fileClient.protocolReady))
                    ) {
                        route = AppRoute.Home
                        localFilesUi.close()
                        streamingUi.localMenu = false
                    }
                }

                // Refresh the home device list periodically (and on resume) so online/offline
                // state follows the cloud instead of staying stale until a manual refresh.
                LaunchedEffect(
                    hasToken,
                    api,
                    route,
                    sessionController?.videoTrack,
                    deviceManageOpen,
                    resumeTick,
                ) {
                    if (!hasToken || api == null) return@LaunchedEffect
                    while (true) {
                        if (this@MainActivity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                            route == AppRoute.Home &&
                            sessionController?.videoTrack == null &&
                            !deviceManageOpen &&
                            !deviceManage.busy
                        ) {
                            refreshDevices()
                        }
                        kotlinx.coroutines.delay(15_000)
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

                // Shutdown from device management: once the temporary control session is
                // ready, send SimpleAction 12 (SHUTDOWN_SYSTEM), then release the session.
                LaunchedEffect(
                    sessionController?.protocolReady,
                    sessionController?.stage,
                    pendingShutdownDeviceId,
                ) {
                    val target = pendingShutdownDeviceId ?: return@LaunchedEffect
                    val client = sessionController ?: return@LaunchedEffect
                    if (activeDeviceId != target) {
                        pendingShutdownDeviceId = null
                        if (deviceManage.busy) deviceManage.failAction("关机操作已取消")
                        return@LaunchedEffect
                    }
                    if (client.protocolReady) {
                        pendingShutdownDeviceId = null
                        val sent = client.sendSystemAction(12, "device_manage_shutdown")
                        if (sent) {
                            deviceManage.finishAction("已发送关机请求（以电脑端结果为准）")
                            shellNotice = "已向 ${activeDeviceName ?: "设备"} 发送关机请求"
                            lifecycleScope.launch {
                                kotlinx.coroutines.delay(1500)
                                if (fileOnlySession && activeDeviceId == target && route != AppRoute.Files) {
                                    disconnectSession()
                                }
                            }
                        } else {
                            deviceManage.failAction("关机请求发送失败")
                            if (fileOnlySession && activeDeviceId == target) disconnectSession()
                        }
                        return@LaunchedEffect
                    }
                    if (client.stage == SessionStage.FAILED) {
                        pendingShutdownDeviceId = null
                        val reason = client.message?.takeIf { it.isNotBlank() } ?: "连接失败"
                        deviceManage.failAction("关机失败：$reason")
                        if (fileOnlySession && activeDeviceId == target) disconnectSession()
                    }
                }
                LaunchedEffect(pendingShutdownDeviceId) {
                    val target = pendingShutdownDeviceId ?: return@LaunchedEffect
                    kotlinx.coroutines.delay(30_000)
                    if (pendingShutdownDeviceId == target) {
                        pendingShutdownDeviceId = null
                        if (deviceManage.busy) deviceManage.failAction("关机失败：连接超时")
                        if (fileOnlySession && activeDeviceId == target) disconnectSession()
                    }
                }

                LaunchedEffect(duoSettings.viewOnly) {
                    if (duoSettings.viewOnly) {
                        sessionController?.cancelFileTransfer()
                        localFilesUi.close()
                        if (route == AppRoute.Files) closeFiles()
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
                    if (layout == HostLayout.SINGLE_TOP && sessionExpired) {
                        SessionExpiredOverlay {
                            sessionExpired = false
                            logoutAccount()
                        }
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
                    if (layout == HostLayout.SINGLE_TOP) {
                        GamepadStylePromptOverlay(
                            visible = gamepadStylePromptVisible,
                            focusedIndex = gamepadPromptIndex,
                            currentStyle = duoSettings.gamepadStyle,
                            onChoose = ::chooseGamepadStyle,
                            onSkip = ::skipGamepadStylePrompt,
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
            Stage.KEY_SETUP -> {
                val controller = keySetupController
                when {
                    layout == HostLayout.DUAL && controller != null ->
                        KeySetupTopPane(controller = controller)

                    layout == HostLayout.SINGLE_TOP && controller != null ->
                        KeySetupScreen(controller = controller)

                    else -> BlackHost(modifier = Modifier.fillMaxSize())
                }
            }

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
                            modifier = Modifier.fillMaxSize(),
                        )

                        HostLayout.SINGLE_TOP -> AccountPageContent()

                        HostLayout.SINGLE_BOTTOM -> BlackHost(modifier = Modifier.fillMaxSize())
                    }
                }

                AppRoute.Files -> {
                    val client = sessionController
                    if (client != null && (client.videoTrack != null || client.protocolReady)) {
                        when (layout) {
                            HostLayout.DUAL -> FileTransferTopOverview(
                                filesUi = filesUi,
                                localFilesUi = localFilesUi,
                                tasks = client.transferTasks,
                                history = client.transferHistory,
                                remotePath = client.fileState.path,
                                deviceName = activeDeviceName ?: "远程设备",
                                modifier = Modifier.fillMaxSize(),
                            )

                            HostLayout.SINGLE_TOP ->
                                FilesRouteContent(client, Modifier.fillMaxSize())

                            HostLayout.SINGLE_BOTTOM ->
                                BlackHost(modifier = Modifier.fillMaxSize())
                        }
                    } else {
                        BlackHost(modifier = Modifier.fillMaxSize())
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
                            osdEnabled = duoSettings.osdEnabled,
                            osdPosition = duoSettings.osdPosition,
                            osdOpacity = duoSettings.osdOpacity,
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
        Box(Modifier.fillMaxSize()) {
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

                AppRoute.Files -> if (client != null && (video != null || client.protocolReady)) {
                    FilesRouteContent(client, Modifier.fillMaxSize())
                } else {
                    BlackHost(modifier = Modifier.fillMaxSize())
                }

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

            Stage.KEY_SETUP -> {
                val controller = keySetupController
                when {
                    layout == HostLayout.DUAL && controller != null ->
                        KeySetupBottomPane(controller = controller)

                    controller != null && layout == HostLayout.SINGLE_BOTTOM ->
                        KeySetupScreen(controller = controller)

                    else -> BlackHost(modifier = Modifier.fillMaxSize())
                }
            }
        }
        if (sessionExpired) {
            SessionExpiredOverlay {
                sessionExpired = false
                logoutAccount()
            }
        }
        }
    }

    private fun ensureKeySetupController(): KeySetupController {
        keySetupController?.let { return it }
        val created = KeySetupController(
            context = applicationContext,
            secure = secure,
            scope = lifecycleScope,
            onReady = { hasKey = true },
            onRequestPermission = ::requestKeySetupPermission,
            onExit = { finish() },
        )
        keySetupController = created
        return created
    }

    private fun requestKeySetupPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appUri = Uri.parse("package:$packageName")
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, appUri)
            runCatching { startActivity(intent) }.onFailure {
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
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

    private fun onStoragePermissionResult() {
        keySetupController?.onResumeCheck()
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
        pendingShutdownDeviceId = null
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
        pendingShutdownDeviceId = null
        shellNotice = "正在连接 ${device.name}…"
        route = AppRoute.Home
        showHelp = false
        streamingUi.resetForNewSession()
        val effective = memberState.effective(duoSettings)
        sessionController?.connect(
            device.id,
            effective.toConnectOptions(fileTransfer = true),
            effective.toStreamerData(),
            fileTransferOnly = true,
        )
    }

    private fun disconnectSession() {
        sessionController?.disconnect()
        activeDeviceId = null
        activeDeviceName = null
        fileOnlySession = false
        pendingFilesDeviceId = null
        pendingShutdownDeviceId = null
        route = AppRoute.Home
        settingsReturnRoute = AppRoute.Home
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
            fileTransferOnly = fileOnlySession,
        )
    }

    private fun openSettings(initial: SettingsCategory? = null) {
        streamingUi.localMenu = false
        settingsReturnRoute = when (route) {
            AppRoute.Account -> AppRoute.Account
            else -> AppRoute.Home
        }
        settingsInitialCategory = initial
        route = AppRoute.Settings
    }

    private fun openPreferences() {
        openSettings(SettingsCategory.PICTURE)
    }

    private fun closeSettings() {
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

            DeviceManageAction.SHUTDOWN -> {
                if (!device.online) {
                    deviceManage.error = "设备已离线，无法关机"
                } else if (activeDeviceId != null && activeDeviceId != device.id) {
                    deviceManage.error = "请先断开当前连接的设备，再执行关机"
                } else {
                    deviceManage.begin(action, device.name)
                }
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

            DeviceManageAction.SHUTDOWN -> startDeviceShutdown(device)

            DeviceManageAction.REMOVE -> runDeviceAction(
                success = "已从账号移除 ${device.name}",
                block = { it.unbindDevice(device.id, device.shared) },
            )
        }
    }

    /**
     * Shutdown is a host control action (SimpleAction 12), not an account cloud API.
     * Reuse the current session when it already controls this device; otherwise open a
     * temporary capture-free session, wait for the CONTROL handshake, send it, then close.
     * The temporary session uses CT_FILETRANSFER so the host neither captures the desktop
     * nor engages its privacy screen while we only need the control channel.
     */
    private fun startDeviceShutdown(device: DemoDevice) {
        val client = sessionController
        if (client == null) {
            deviceManage.failAction("会话未就绪")
            return
        }
        if (duoSettings.viewOnly) {
            deviceManage.failAction("仅观看模式下不能关机")
            return
        }
        val currentId = activeDeviceId
        if (currentId != null && currentId != device.id) {
            deviceManage.failAction("请先断开当前连接的设备，再执行关机")
            return
        }
        deviceManage.updateBusy(true)
        deviceManage.error = null
        if (currentId == device.id &&
            client.protocolReady &&
            client.stage != SessionStage.FAILED
        ) {
            val sent = client.sendSystemAction(12, "device_manage_shutdown")
            if (sent) {
                deviceManage.finishAction("已发送关机请求（以电脑端结果为准）")
                shellNotice = "已向 ${device.name} 发送关机请求"
                if (fileOnlySession && route != AppRoute.Files) {
                    val runDevice = device.id
                    lifecycleScope.launch {
                        kotlinx.coroutines.delay(1500)
                        if (fileOnlySession && activeDeviceId == runDevice && route != AppRoute.Files) {
                            disconnectSession()
                        }
                    }
                }
            } else {
                deviceManage.failAction("关机请求发送失败")
            }
            return
        }
        rememberRecentDevice(device.id)
        activeDeviceId = device.id
        activeDeviceName = device.name
        fileOnlySession = true
        pendingFilesDeviceId = null
        pendingShutdownDeviceId = device.id
        shellNotice = "正在连接 ${device.name} 以发送关机请求…"
        route = AppRoute.Home
        showHelp = false
        streamingUi.resetForNewSession()
        val effective = memberState.effective(duoSettings)
        client.connect(
            device.id,
            effective.toConnectOptions(fileTransfer = true),
            effective.toStreamerData(),
            fileTransferOnly = true,
        )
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
                val client = sessionController
                if (client == null || (client.videoTrack == null && !client.protocolReady)) {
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
        val updateInfo by updateViewModel.available.collectAsState()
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
                overlayOpen = updateOverlayOpen || vipRecovered || sessionExpired || deviceManageOpen,
                showUpdateBadge = updateInfo != null,
                onUpdateClick = ::openUpdateOverlay,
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
                    filesAvailable = managed.online && activeDeviceId == managed.id &&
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
            initialCategory = settingsInitialCategory,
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
                    local.open(LocalPickerMode.DOWNLOAD)
                    local.beginAt(LocalLocation("internal", "本机存储", "/storage/emulated/0"))
                    local.push(LocalLocation("internal", "Download", "/storage/emulated/0/Download"))
                    ui.screen = FilesScreenPage.DOWNLOAD_LOCAL
                }

                "upload1" -> {
                    ui.screen = FilesScreenPage.UPLOAD_LOCAL
                    local.open(LocalPickerMode.UPLOAD)
                    local.beginAt(LocalLocation("internal", "本机存储", "/storage/emulated/0"))
                }

                "upload2" -> {
                    ui.toggleLocalPick(
                        LocalEntry("report.pdf", false, 4_800_000, 0, "/storage/emulated/0/Download/report.pdf"),
                    )
                    ui.beginUploadPending()
                    local.open(LocalPickerMode.UPLOAD)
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
    }

    private fun closeAccount() {
        route = AppRoute.Home
    }


    private fun startLocalFlow(mode: LocalPickerMode) {
        localFilesUi.open(mode = mode)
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
        route = AppRoute.Home
    }



    private fun accountRefresh() {
        refreshDevices()
        api?.let { client ->
            lifecycleScope.launch { loadAccountInfo(client) }
        }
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
            gamepadStyleChosen = next.gamepadStyleChosen ||
                previous.gamepadStyleChosen ||
                next.gamepadStyle != previous.gamepadStyle,
        )
        duoSettings = resolved
        inputRouter.style = resolved.gamepadStyle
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
            member = memberState,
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
            superScreenResolution = resolved.superScreenResolution,
            superScreenScale = resolved.superScreenScale,
            streamQuality = resolved.quality,
            streamBitrateMbps = resolved.bitrateMbps,
            streamFps = resolved.fps,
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
        if (devicesLoading) return
        devicesLoading = true
        deviceError = null
        try {
            val remote = withContext(Dispatchers.IO) { client.getDevices() }
            devices = sortDevices(
                remote.map { it.toUi() },
                DeviceSort.fromStorage(duoSettings.deviceSort),
                duoSettings.recentDeviceIds,
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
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
            sessionController?.configure(
                member = member,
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
                superScreenResolution = duoSettings.superScreenResolution,
                superScreenScale = duoSettings.superScreenScale,
                streamQuality = duoSettings.quality,
                streamBitrateMbps = duoSettings.bitrateMbps,
                streamFps = duoSettings.fps,
            )
        }.onFailure {
            if (isAuthExpired(it)) sessionExpired = true
        }
    }

    private fun UuApiClient.Device.toUi(): DemoDevice = DemoDevice(
        id = id,
        name = name,
        os = os,
        online = online,
        version = version,
        shared = shared,
    )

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


    private fun handleBack() {
        if (host.layout == HostLayout.SINGLE_BOTTOM) {
            // Never leave a black top Activity behind: return to the top single layout.
            host.useSingleTop()
        } else {
            finish()
        }
    }

    private fun copyStreamDiagnostics() {
        val client = sessionController ?: return
        val stats = client.stats
        val effective = memberState.effective(duoSettings)
        val text = buildString {
            appendLine("UUYC-Duo 串流诊断")
            appendLine("设备：${activeDeviceName ?: "—"}")
            appendLine("画面：${if (stats.width > 0) "${stats.width}×${stats.height}" else "${effective.resolution}"}")
            appendLine("帧率：${String.format(Locale.US, "%.0f", stats.fps)} FPS")
            appendLine("码率：${String.format(Locale.US, "%.1f", stats.bitrateMbps)} Mbps")
            appendLine("延迟：${String.format(Locale.US, "%.0f", stats.rttMs)} ms")
            appendLine("丢包：${stats.packetsLost} pkts")
            appendLine("丢帧：${stats.droppedFrames}")
            appendLine("首帧：${if (stats.firstFrameMs >= 0) "${stats.firstFrameMs} ms" else "—"}")
            appendLine("编码：${stats.codec?.removePrefix("video/") ?: "H.264"}")
            appendLine("会话：${stats.elapsedSeconds} s")
            appendLine("输入：${if (duoSettings.viewOnly) "仅观看" else "手柄 ${gamepadMode.label}"}")
        }
        runCatching {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("UUYC-Duo 诊断", text))
            Toast.makeText(this, "诊断信息已复制", Toast.LENGTH_SHORT).show()
            streamingUi.logEvent("已复制诊断信息")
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
        if (gamepadStylePromptVisible) return
        if (updateOverlayOpen) {
            closeUpdateOverlay()
            return
        }
        if (showHelp) {
            showHelp = false
            return
        }
        if (!hasKey) {
            if (keySetupController?.handleBack() != true) finish()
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
        when (route) {
            AppRoute.Settings -> closeSettings()
            AppRoute.Account -> closeAccount()
            AppRoute.Files -> filesFlowBack()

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
        if (host.layout == HostLayout.SINGLE_TOP) {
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
                if (gamepadStylePromptVisible && handleGamepadStylePromptKey(event)) {
                    true
                } else if (currentStage() == Stage.KEY_SETUP) {
                    // First-use dual-screen panes use Compose focus; KeySetupBottomPane's
                    // preview handler owns B/Back, and LumaFocusable owns A/Center/Enter.
                    false
                } else if (handleGlobalKey(event)) {
                    true
                } else if (shellOwnsInput()) {
                    false
                } else {
                    when (currentStage()) {
                        Stage.LOGIN -> handleLoginKey(Stage.LOGIN, event)
                        Stage.HOME -> when (route) {
                            AppRoute.Settings, AppRoute.Account, AppRoute.Files -> false
                            AppRoute.Home -> when {
                                sessionController?.videoTrack != null -> handleStreamingKey(event)
                                else -> false
                            }
                        }

                        else -> false
                    }
                }
            },
            onGenericMotionEvent = { event ->
                when {
                    gamepadStylePromptVisible && handleGamepadStylePromptMotion(event) -> true
                    handleStreamingMotion(event) -> true
                    else -> handleShellStick(event)
                }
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
                        if (host.layout != HostLayout.SINGLE_TOP) {
                            GamepadStylePromptOverlay(
                                visible = gamepadStylePromptVisible,
                                focusedIndex = gamepadPromptIndex,
                                currentStyle = duoSettings.gamepadStyle,
                                onChoose = ::chooseGamepadStyle,
                                onSkip = ::skipGamepadStylePrompt,
                            )
                        }
                    }
                }
            }
        }
        created.show()
        presentation = created
        applyWindowTheme(resolvedDarkTheme())
        updateKeepScreenOn()
    }

    private fun resolvedDarkTheme(): Boolean = when (duoSettings.theme) {
        "light" -> false
        "system" -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        else -> true
    }

    private fun applyWindowTheme(dark: Boolean) {
        val bg = (if (dark) DarkLumaPalette.Bg else LightLumaPalette.Bg).toArgb()
        window.setBackgroundDrawable(ColorDrawable(bg))
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
        presentation?.window?.apply {
            setBackgroundDrawable(ColorDrawable(bg))
            statusBarColor = bg
            navigationBarColor = bg
        }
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
        if (gamepadStylePromptVisible && handleGamepadStylePromptKey(event)) return true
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
            if (route == AppRoute.Home && sessionController?.videoTrack != null &&
                handleStreamingKey(event)
            ) {
                return true
            }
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
        if (gamepadStylePromptVisible && handleGamepadStylePromptMotion(event)) return true
        if (hasKey && hasToken && handleStreamingMotion(event)) return true
        if (handleShellStick(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    private fun moveGamepadStylePrompt(delta: Int) {
        gamepadPromptIndex = (gamepadPromptIndex + delta + 3) % 3
    }

    private fun chooseGamepadStyle(style: GamepadStyle) {
        updateSettings(
            duoSettings.copy(
                gamepadStyle = style,
                gamepadStyleChosen = true,
            ),
        )
    }

    private fun skipGamepadStylePrompt() {
        if (!gamepadStylePromptVisible) return
        updateSettings(duoSettings.copy(gamepadStyleChosen = true))
    }

    private fun confirmGamepadStylePrompt() {
        if (!gamepadStylePromptVisible) return
        when (gamepadPromptIndex) {
            0 -> chooseGamepadStyle(GamepadStyle.XBOX)
            1 -> chooseGamepadStyle(GamepadStyle.RETRO)
            else -> skipGamepadStylePrompt()
        }
    }

    private fun handleGamepadStylePromptKey(event: KeyEvent): Boolean {
        if (!gamepadStylePromptVisible) return false
        val code = event.keyCode
        val consumed = isPadKey(code) ||
            code == KeyEvent.KEYCODE_DPAD_CENTER ||
            code == KeyEvent.KEYCODE_ENTER ||
            code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            code == KeyEvent.KEYCODE_BACK ||
            code == KeyEvent.KEYCODE_ESCAPE
        if (!consumed) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP ->
                    moveGamepadStylePrompt(-1)

                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN ->
                    moveGamepadStylePrompt(1)

                // Accept both face buttons before the physical layout has been chosen:
                // the bottom button is the only visible confirm affordance on both styles.
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                -> confirmGamepadStylePrompt()

                // Modal: Back/Escape keep the prompt open until a style is confirmed.
                else -> Unit
            }
        }
        return true
    }

    private fun handleGamepadStylePromptMotion(event: MotionEvent): Boolean {
        if (!gamepadStylePromptVisible) return false
        if (event.source and InputDevice.SOURCE_JOYSTICK == 0 &&
            event.source and InputDevice.SOURCE_GAMEPAD == 0
        ) {
            return false
        }
        val now = android.os.SystemClock.uptimeMillis()
        val x = event.getAxisValue(MotionEvent.AXIS_X)
        val y = event.getAxisValue(MotionEvent.AXIS_Y)
        val horizontal = kotlin.math.abs(x) >= kotlin.math.abs(y)
        val threshold = 0.6f
        val direction = when {
            horizontal && x > threshold -> KeyEvent.KEYCODE_DPAD_RIGHT
            horizontal && x < -threshold -> KeyEvent.KEYCODE_DPAD_LEFT
            !horizontal && y > threshold -> KeyEvent.KEYCODE_DPAD_DOWN
            !horizontal && y < -threshold -> KeyEvent.KEYCODE_DPAD_UP
            else -> 0
        }
        if (direction == 0) {
            promptStickDirection = 0
            return true
        }
        if (direction != promptStickDirection || now - promptStickAt >= 420) {
            promptStickDirection = direction
            promptStickAt = now
            val delta = if (direction == KeyEvent.KEYCODE_DPAD_LEFT ||
                direction == KeyEvent.KEYCODE_DPAD_UP
            ) -1 else 1
            moveGamepadStylePrompt(delta)
        }
        return true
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
                gamepadForwarding &&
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
        if (route != AppRoute.Home) return false
        if (sessionController?.videoTrack == null) return false
        if (!gamepadForwarding) return false
        if (inputOverlayOwnsScreen()) return false
        return sessionController?.handleGamepadKey(event.keyCode, event.action) == true
    }

    private fun handleStreamingMotion(event: MotionEvent): Boolean {
        if (route != AppRoute.Home) return false
        if (sessionController?.videoTrack == null) return false
        if (!gamepadForwarding) return false
        if (inputOverlayOwnsScreen()) return false
        return sessionController?.handleGamepadMotion(event) == true
    }

    private fun inputOverlayOwnsScreen(): Boolean =
        streamingUi.localMenu ||
            streamingUi.streamSettingsOpen ||
            streamingUi.superScreenOpen ||
            streamingUi.screenPanelOpen ||
            systemImeActive ||
            showHelp ||
            pipMode

    private fun isPadKey(code: Int): Boolean =
        GamepadMapper.controlForKey(code) != null ||
            code == KeyEvent.KEYCODE_BUTTON_L2 ||
            code == KeyEvent.KEYCODE_BUTTON_R2

    /** Keys the file page/local picker consume itself; Compose must not scroll or focus on them. */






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


    private fun selectedDevice(): DemoDevice? =
        devices.firstOrNull { it.id == selectedId.value } ?: devices.firstOrNull()



    private fun handleLoginKey(stage: Stage, event: KeyEvent): Boolean {
        val controller = loginController ?: return false
        if (stage != Stage.LOGIN || event.action != KeyEvent.ACTION_UP) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                controller.moveFocus(LoginNav.UP)
                true
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                controller.moveFocus(LoginNav.DOWN)
                true
            }

            KeyEvent.KEYCODE_DPAD_LEFT -> {
                controller.moveFocus(LoginNav.LEFT)
                true
            }

            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                controller.moveFocus(LoginNav.RIGHT)
                true
            }

            // Canonical action (Y) refreshes QR; secondary (X) toggles SMS/QR on both panes.
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (controller.mode == LoginMode.QR) controller.refreshQr()
                true
            }

            KeyEvent.KEYCODE_BUTTON_X -> {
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
        resumeTick++
        keySetupController?.onResumeCheck()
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
private fun SessionExpiredOverlay(onRelogin: () -> Unit) {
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
                onClick = onRelogin,
                modifier = Modifier.fillMaxWidth(),
                accent = true,
                focusRequester = loginFocus,
            )
        }
    }
}

@Composable
private fun BootCover(modifier: Modifier = Modifier) {
    val colors = LocalDuoColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg),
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
