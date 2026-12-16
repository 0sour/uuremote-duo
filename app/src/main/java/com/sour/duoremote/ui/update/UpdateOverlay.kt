@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.sour.duoremote.ui.update

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.BuildConfig
import com.sour.duoremote.data.update.UpdateInfo
import com.sour.duoremote.data.update.UpdateSource
import com.sour.duoremote.ui.luma.DuoKeys
import com.sour.duoremote.ui.luma.LocalDuoFocusMemory
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.luma.lumaFocusRing
import com.sour.duoremote.ui.shell.DuoTextButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Bottom-screen update sheet. This is deliberately an in-tree overlay, not a Compose Dialog:
 * Dialog/AlertDialog/ModalBottomSheet cannot be hosted by a Presentation.
 *
 * Left: release notes, scrollable with Up/Down; right: download/install actions.
 */
@Composable
fun UpdateOverlay(
    viewModel: UpdateViewModel,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val update = viewModel.available.collectAsState().value
    val keys = LocalDuoKeys.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val infoFocus = remember { FocusRequester() }
    val cnFocus = remember { FocusRequester() }
    val githubFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    val installFocus = remember { FocusRequester() }
    val permissionFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    var firstState by remember { mutableStateOf(true) }

    val simpleMode = update == null ||
        state is UpdateUiState.Checking ||
        state is UpdateUiState.Latest ||
        (state as? UpdateUiState.Error)?.kind == UpdateErrorKind.CHECK

    fun close() {
        if (state is UpdateUiState.Downloading) viewModel.cancelDownload()
        onClose()
    }

    val currentClose by rememberUpdatedState { close() }
    BackHandler { currentClose() }

    val focusMemory = LocalDuoFocusMemory.current
    val restoreFocus = remember { focusMemory?.last }
    val view = LocalView.current
    DisposableEffect(Unit) {
        onDispose {
            val target = restoreFocus ?: return@onDispose
            view.post { runCatching { target.requestFocus() } }
        }
    }

    LaunchedEffect(simpleMode) {
        delay(80)
        if (simpleMode) {
            val target = when (state) {
                is UpdateUiState.Error, UpdateUiState.Idle -> retryFocus
                else -> closeFocus
            }
            runCatching { target.requestFocus() }
        } else {
            runCatching { infoFocus.requestFocus() }
        }
    }

    LaunchedEffect(state) {
        if (firstState) {
            firstState = false
            return@LaunchedEffect
        }
        delay(70)
        if (simpleMode) {
            val target = when (state) {
                is UpdateUiState.Error, UpdateUiState.Idle -> retryFocus
                else -> closeFocus
            }
            runCatching { target.requestFocus() }
        } else {
            val target = when (val current = state) {
                is UpdateUiState.Downloading -> cancelFocus
                is UpdateUiState.Ready -> installFocus
                is UpdateUiState.NeedsPermission -> permissionFocus
                is UpdateUiState.Error ->
                    if (current.kind == UpdateErrorKind.INSTALL) installFocus else {
                        if (update?.downloadUrl(UpdateSource.CN) != null) cnFocus else githubFocus
                    }
                else -> if (update?.downloadUrl(UpdateSource.CN) != null) cnFocus else githubFocus
            }
            runCatching { target.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LumaColors.Scrim)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { currentClose() })
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (event.key == DuoKeys.Back || event.key == Key.Escape) {
                    currentClose()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (simpleMode) {
            UpdateCheckPanel(
                state = state,
                retryFocus = retryFocus,
                closeFocus = closeFocus,
                onRetry = { viewModel.check(manual = true) },
                onClose = { currentClose() },
            )
        } else {
            val info = update ?: return@Box
            val cnUrl = info.downloadUrl(UpdateSource.CN)
            val githubUrl = info.downloadUrl(UpdateSource.GITHUB)
            val sourceFocus = if (cnUrl != null) cnFocus else githubFocus
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 600.dp)
                    .heightIn(min = 340.dp, max = 392.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(LumaColors.Surface2)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(18.dp))
                    .pointerInput(Unit) { detectTapGestures(onTap = { }) }
                    .padding(14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    UpdateInfoPane(
                        update = info,
                        state = state,
                        scrollState = scrollState,
                        focusRequester = infoFocus,
                        onScrollPage = { delta ->
                            scope.launch { scrollState.animateScrollBy(delta * density.density) }
                        },
                        onRight = {
                            val target = when (val current = state) {
                                is UpdateUiState.Downloading -> cancelFocus
                                is UpdateUiState.Ready -> installFocus
                                is UpdateUiState.NeedsPermission -> permissionFocus
                                is UpdateUiState.Error ->
                                    if (current.kind == UpdateErrorKind.INSTALL) installFocus
                                    else sourceFocus
                                else -> sourceFocus
                            }
                            runCatching { target.requestFocus() }
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    UpdateActionPane(
                        update = info,
                        state = state,
                        cnUrl = cnUrl,
                        githubUrl = githubUrl,
                        cnFocus = cnFocus,
                        githubFocus = githubFocus,
                        infoFocus = infoFocus,
                        cancelFocus = cancelFocus,
                        installFocus = installFocus,
                        permissionFocus = permissionFocus,
                        retryFocus = retryFocus,
                        viewModel = viewModel,
                        modifier = Modifier.width(180.dp).fillMaxHeight(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "↑↓ 滚动更新内容 · → 切换操作 · ${keys.back} 关闭",
                    color = LumaColors.Tertiary,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun UpdateCheckPanel(
    state: UpdateUiState,
    retryFocus: FocusRequester,
    closeFocus: FocusRequester,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .widthIn(max = 420.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(18.dp))
            .pointerInput(Unit) { detectTapGestures(onTap = { }) }
            .padding(18.dp),
    ) {
        when (state) {
            is UpdateUiState.Checking -> {
                Text("正在检查更新", style = LumaType.titleM, color = LumaColors.Text)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = LumaColors.Accent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "正在访问国内源与 GitHub…",
                        style = LumaType.caption,
                        color = LumaColors.Secondary,
                    )
                }
                Spacer(Modifier.height(16.dp))
                DuoTextButton(
                    "关闭",
                    onClick = onClose,
                    focusRequester = closeFocus,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is UpdateUiState.Latest -> {
                Text("已是最新版本", style = LumaType.titleM, color = LumaColors.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "当前 v${BuildConfig.VERSION_NAME} 已是最新版本。",
                    style = LumaType.caption,
                    color = LumaColors.Secondary,
                )
                Spacer(Modifier.height(16.dp))
                DuoTextButton(
                    "好的",
                    onClick = onClose,
                    accent = true,
                    focusRequester = closeFocus,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is UpdateUiState.Error -> {
                Text("检查更新失败", style = LumaType.titleM, color = LumaColors.Text)
                Spacer(Modifier.height(6.dp))
                Text(state.message, style = LumaType.caption, color = LumaColors.Warning)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DuoTextButton(
                        "关闭",
                        onClick = onClose,
                        focusRequester = closeFocus,
                        modifier = Modifier.weight(1f),
                    )
                    DuoTextButton(
                        "重试",
                        onClick = onRetry,
                        accent = true,
                        focusRequester = retryFocus,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            else -> {
                Text("检查更新", style = LumaType.titleM, color = LumaColors.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "当前 v${BuildConfig.VERSION_NAME}。检查国内源与 GitHub 上的最新版本。",
                    style = LumaType.caption,
                    color = LumaColors.Secondary,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DuoTextButton(
                        "关闭",
                        onClick = onClose,
                        focusRequester = closeFocus,
                        modifier = Modifier.weight(1f),
                    )
                    DuoTextButton(
                        "检查",
                        onClick = onRetry,
                        accent = true,
                        focusRequester = retryFocus,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateInfoPane(
    update: UpdateInfo,
    state: UpdateUiState,
    scrollState: androidx.compose.foundation.ScrollState,
    focusRequester: FocusRequester,
    onScrollPage: (Float) -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .focusRequester(focusRequester)
            .focusProperties {
                left = FocusRequester.Cancel
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
            }
            .onFocusChanged { focused = it.isFocused }
            .lumaFocusRing(12.dp, focused, outer = true)
            .clip(shape)
            .background(LumaColors.Surface1)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> {
                        onScrollPage(-120f)
                        true
                    }
                    Key.DirectionDown -> {
                        onScrollPage(120f)
                        true
                    }
                    Key.DirectionRight,
                    Key.DirectionCenter,
                    Key.Enter,
                    Key.NumPadEnter,
                    DuoKeys.Confirm,
                    -> {
                        onRight()
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .verticalScroll(scrollState)
            .padding(14.dp),
    ) {
        Text(
            text = "发现新版本",
            color = LumaColors.Tertiary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "v${update.versionName}",
            color = LumaColors.Text,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "当前 v${BuildConfig.VERSION_NAME}" +
                if (update.channel.isNotBlank() && !update.channel.equals("stable", true)) {
                    " · 测试版"
                } else {
                    ""
                },
            color = LumaColors.Secondary,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = formatBytes(update.size) +
                if (update.publishedAt.isNotBlank()) " · ${shortDate(update.publishedAt)}" else "",
            color = LumaColors.Tertiary,
            fontSize = 10.sp,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(LumaColors.Outline),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "更新内容",
            color = LumaColors.Text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = update.notes.ifBlank { "本次更新未提供说明。" },
            color = LumaColors.Secondary,
            fontSize = 11.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "SHA-256 ${update.sha256.take(16)}…",
            color = LumaColors.Tertiary,
            fontSize = 8.sp,
            lineHeight = 12.sp,
        )
        if (state is UpdateUiState.Installing) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "正在打开系统安装器…",
                color = LumaColors.Accent,
                fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun UpdateActionPane(
    update: UpdateInfo,
    state: UpdateUiState,
    cnUrl: String?,
    githubUrl: String?,
    cnFocus: FocusRequester,
    githubFocus: FocusRequester,
    infoFocus: FocusRequester,
    cancelFocus: FocusRequester,
    installFocus: FocusRequester,
    permissionFocus: FocusRequester,
    retryFocus: FocusRequester,
    viewModel: UpdateViewModel,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = when (val current = state) {
                is UpdateUiState.Downloading -> "下载中"
                is UpdateUiState.Ready -> "安装更新"
                is UpdateUiState.NeedsPermission -> "安装权限"
                is UpdateUiState.Installing -> "正在安装"
                is UpdateUiState.Error ->
                    if (current.kind == UpdateErrorKind.INSTALL) "安装失败" else "下载源"
                else -> "选择下载源"
            },
            color = LumaColors.Text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(10.dp))

        when (val current = state) {
            is UpdateUiState.Downloading -> DownloadProgressPane(
                state = current,
                infoFocus = infoFocus,
                cancelFocus = cancelFocus,
                onCancel = { viewModel.cancelDownload() },
            )

            is UpdateUiState.Ready -> ReadyPane(
                state = current,
                infoFocus = infoFocus,
                installFocus = installFocus,
                onInstall = { viewModel.install() },
            )

            is UpdateUiState.NeedsPermission -> PermissionPane(
                infoFocus = infoFocus,
                permissionFocus = permissionFocus,
                retryFocus = retryFocus,
                onOpenSettings = { viewModel.openInstallPermissionSettings() },
                onRetry = { viewModel.install() },
            )

            is UpdateUiState.Installing -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = LumaColors.Accent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("正在打开系统安装器…", color = LumaColors.Secondary, fontSize = 10.sp)
                }
            }

            is UpdateUiState.Error -> {
                Text(
                    text = current.message,
                    color = LumaColors.Error,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                )
                Spacer(Modifier.height(10.dp))
                if (current.kind == UpdateErrorKind.INSTALL) {
                    DuoTextButton(
                        "重试安装",
                        onClick = { viewModel.install() },
                        accent = true,
                        focusRequester = installFocus,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    DuoTextButton(
                        "重新下载",
                        onClick = { viewModel.dismissError() },
                        focusRequester = cancelFocus,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    SourceButtons(
                        cnUrl = cnUrl,
                        githubUrl = githubUrl,
                        cnFocus = cnFocus,
                        githubFocus = githubFocus,
                        infoFocus = infoFocus,
                        onCn = { viewModel.startDownload(UpdateSource.CN) },
                        onGithub = { viewModel.startDownload(UpdateSource.GITHUB) },
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("国内源失败时请改用 GitHub。", color = LumaColors.Tertiary, fontSize = 9.sp)
                }
            }

            else -> {
                SourceButtons(
                    cnUrl = cnUrl,
                    githubUrl = githubUrl,
                    cnFocus = cnFocus,
                    githubFocus = githubFocus,
                    infoFocus = infoFocus,
                    onCn = { viewModel.startDownload(UpdateSource.CN) },
                    onGithub = { viewModel.startDownload(UpdateSource.GITHUB) },
                )
                Spacer(Modifier.height(10.dp))
                Text("国内源优先；GitHub 作为备用。", color = LumaColors.Tertiary, fontSize = 9.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "v${update.versionName}",
            color = LumaColors.Tertiary,
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun SourceButtons(
    cnUrl: String?,
    githubUrl: String?,
    cnFocus: FocusRequester,
    githubFocus: FocusRequester,
    infoFocus: FocusRequester,
    onCn: () -> Unit,
    onGithub: () -> Unit,
) {
    UpdateSourceButton(
        title = UpdateSource.CN.title,
        subtitle = if (cnUrl != null) UpdateSource.CN.subtitle else "当前清单未提供",
        primary = true,
        enabled = cnUrl != null,
        focusRequester = cnFocus,
        infoFocus = infoFocus,
        otherFocus = githubFocus,
        onClick = onCn,
    )
    Spacer(Modifier.height(8.dp))
    UpdateSourceButton(
        title = UpdateSource.GITHUB.title,
        subtitle = if (githubUrl != null) UpdateSource.GITHUB.subtitle else "当前清单未提供",
        primary = false,
        enabled = githubUrl != null,
        focusRequester = githubFocus,
        infoFocus = infoFocus,
        otherFocus = cnFocus,
        onClick = onGithub,
    )
}

@Composable
private fun UpdateSourceButton(
    title: String,
    subtitle: String,
    primary: Boolean,
    enabled: Boolean,
    focusRequester: FocusRequester,
    infoFocus: FocusRequester,
    otherFocus: FocusRequester,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    LumaFocusable(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .focusRequester(focusRequester)
            .focusProperties {
                left = infoFocus
                up = otherFocus
                down = otherFocus
            },
        cornerRadius = 10.dp,
        outerRing = true,
    ) { focused ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    when {
                        !enabled -> LumaColors.Surface1
                        primary -> LumaColors.Accent
                        focused -> LumaColors.Surface3
                        else -> LumaColors.Surface1
                    },
                )
                .border(
                    1.dp,
                    if (primary && enabled) Color.Transparent else LumaColors.Outline,
                    shape,
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = when {
                        !enabled -> LumaColors.Disabled
                        primary -> LumaColors.OnAccent
                        else -> LumaColors.Text
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = when {
                        !enabled -> LumaColors.Disabled
                        primary -> LumaColors.OnAccent.copy(alpha = 0.72f)
                        else -> LumaColors.Tertiary
                    },
                    fontSize = 8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DownloadProgressPane(
    state: UpdateUiState.Downloading,
    infoFocus: FocusRequester,
    cancelFocus: FocusRequester,
    onCancel: () -> Unit,
) {
    Text(
        text = state.source.title,
        color = LumaColors.Accent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
    )
    Spacer(Modifier.height(10.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50))
            .background(LumaColors.Surface4),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(
                    if (state.total > 0) {
                        (state.downloaded.toFloat() / state.total).coerceIn(0f, 1f)
                    } else {
                        0f
                    },
                )
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(LumaColors.Accent),
        )
    }
    Spacer(Modifier.height(7.dp))
    Text(
        text = "${percent(state.downloaded, state.total)} · " +
            "${formatBytes(state.downloaded)} / ${formatBytes(state.total)}",
        color = LumaColors.Secondary,
        fontSize = 9.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(2.dp))
    Text(
        text = formatSpeed(state.speedBytesPerSec),
        color = LumaColors.Tertiary,
        fontSize = 9.sp,
    )
    Spacer(Modifier.height(12.dp))
    DuoTextButton(
        "取消下载",
        onClick = onCancel,
        focusRequester = cancelFocus,
        modifier = Modifier.fillMaxWidth(),
        extraFocusProperties = { left = infoFocus },
    )
}

@Composable
private fun ReadyPane(
    state: UpdateUiState.Ready,
    infoFocus: FocusRequester,
    installFocus: FocusRequester,
    onInstall: () -> Unit,
) {
    Text(
        text = "安装包已下载并校验通过",
        color = LumaColors.Secondary,
        fontSize = 10.sp,
        lineHeight = 15.sp,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = formatBytes(state.file.length()),
        color = LumaColors.Tertiary,
        fontSize = 9.sp,
    )
    Spacer(Modifier.height(12.dp))
    DuoTextButton(
        "安装更新",
        onClick = onInstall,
        accent = true,
        focusRequester = installFocus,
        modifier = Modifier.fillMaxWidth(),
        extraFocusProperties = { left = infoFocus },
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = "安装会重启应用；登录、设置和历史会保留。",
        color = LumaColors.Tertiary,
        fontSize = 9.sp,
        lineHeight = 14.sp,
    )
}

@Composable
private fun PermissionPane(
    infoFocus: FocusRequester,
    permissionFocus: FocusRequester,
    retryFocus: FocusRequester,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
) {
    Text(
        text = "需要允许 DuoRemote 安装未知应用",
        color = LumaColors.Secondary,
        fontSize = 10.sp,
        lineHeight = 15.sp,
    )
    Spacer(Modifier.height(10.dp))
    DuoTextButton(
        "打开权限设置",
        onClick = onOpenSettings,
        accent = true,
        focusRequester = permissionFocus,
        modifier = Modifier.fillMaxWidth(),
        extraFocusProperties = { left = infoFocus },
    )
    Spacer(Modifier.height(8.dp))
    DuoTextButton(
        "已允许，安装",
        onClick = onRetry,
        focusRequester = retryFocus,
        modifier = Modifier.fillMaxWidth(),
        extraFocusProperties = { left = infoFocus },
    )
}

private fun percent(downloaded: Long, total: Long): String =
    if (total <= 0L) "0%" else "${((downloaded * 100L) / total).coerceIn(0L, 100L)}%"

private fun shortDate(value: String): String =
    value.take(10)

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(java.util.Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatSpeed(bytesPerSec: Long): String =
    if (bytesPerSec <= 0L) "--" else "${formatBytes(bytesPerSec)}/s"
