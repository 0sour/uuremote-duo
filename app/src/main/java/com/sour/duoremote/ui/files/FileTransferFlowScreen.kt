package com.sour.duoremote.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.session.QueueTaskStatus
import com.sour.duoremote.session.TransferDirection
import com.sour.duoremote.session.TransferHistoryItem
import com.sour.duoremote.session.TransferHistoryStatus
import com.sour.duoremote.session.TransferItemType
import com.sour.duoremote.session.TransferTask
import com.sour.duoremote.ui.components.duoFocusRing
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaMotion
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal val FlowAccentLine: Color @Composable get() = LumaColors.Accent.copy(alpha = 0.38f)
internal val FlowAccentSoft: Color @Composable get() = LumaColors.Accent.copy(alpha = 0.12f)
internal val FlowSuccessSoft: Color @Composable get() = LumaColors.Success.copy(alpha = 0.12f)
internal val FlowSuccessLine: Color @Composable get() = LumaColors.Success.copy(alpha = 0.28f)
internal val FlowDangerSoft: Color @Composable get() = LumaColors.Error.copy(alpha = 0.08f)
internal val FlowDangerLine: Color @Composable get() = LumaColors.Error.copy(alpha = 0.32f)
internal val FlowRowSelected: Color @Composable get() = LumaColors.Accent.copy(alpha = 0.09f)

internal fun formatTransferSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.1f GB", mb / 1024.0)
}

internal fun formatTransferSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    return formatTransferSize(bytesPerSec) + "/s"
}

internal fun formatTransferMtime(seconds: Long): String {
    if (seconds <= 0L) return "--"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(seconds * 1000L))
}

internal fun formatHistoryTime(timestamp: Long): String {
    if (timestamp <= 0L) return "刚刚"
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = timestamp }
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
    val today = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    if (today) return "今天 $time"
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = yesterday.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return "昨天 $time"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}

internal fun fileTypeLabel(name: String): String {
    val ext = name.substringAfterLast('.', "").trim()
    return if (ext.isEmpty()) "文件" else "${ext.uppercase(Locale.US)} 文件"
}

internal fun flowLeafName(path: String): String {
    val clean = path.trimEnd('\\', '/')
    if (clean.isEmpty()) return path
    if (Regex("^[A-Za-z]:$").matches(clean)) return "$clean 盘"
    val parts = clean.split('\\', '/').filter { it.isNotBlank() }
    return parts.lastOrNull() ?: path
}

@Composable
internal fun rememberFlowKeysHint(): String {
    val keys = LocalDuoKeys.current
    return "${keys.confirm} 确认 · ${keys.back} 返回 · ${keys.action} 多选"
}

internal fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.dp): Modifier = drawBehind {
    val stroke = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2f, stroke / 2f),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(
            width = stroke,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f),
        ),
    )
}

/** Bottom-panel entry point for the redesigned file-transfer flow. */
@Composable
fun FileTransferFlowScreen(
    filesUi: FilesUiState,
    localFilesUi: LocalFilesUiState,
    remoteState: com.sour.duoremote.session.FileTransferState,
    tasks: List<TransferTask>,
    history: List<TransferHistoryItem>,
    deviceName: String,
    onBack: () -> Unit,
    onOpenQueue: () -> Unit,
    onStartRemoteDownload: () -> Unit,
    onStartLocalUpload: () -> Unit,
    onCancelTask: (TransferTask) -> Unit,
    onPauseTask: (TransferTask) -> Unit = {},
    onResumeTask: (TransferTask) -> Unit = {},
    onRetryHistory: (TransferHistoryItem) -> Unit,
    onDeleteHistory: (TransferHistoryItem) -> Unit,
    onClearHistory: () -> Unit,
    onOpenHistory: (TransferHistoryItem) -> Unit,
    onOpenRemoteFolder: (com.sour.duoremote.protocol.file.FileEntry) -> Unit,
    onRemoteDrive: (String) -> Unit,
    onRemoteUp: () -> Unit,
    onRemoteRefresh: () -> Unit,
    onOpenPathEditor: () -> Unit,
    onConfirmPath: () -> Unit,
    onClosePathEditor: () -> Unit,
    onToggleRemotePick: (com.sour.duoremote.protocol.file.FileEntry) -> Unit,
    onRemoteNext: () -> Unit,
    onRemoteUploadHere: () -> Unit,
    onRequestPermission: () -> Unit,
    onSelectLocalVolume: (LocalVolume) -> Unit,
    onLocalUp: () -> Unit,
    onLocalRefresh: () -> Unit,
    onOpenLocalEntry: (LocalEntry) -> Unit,
    onLocalNext: () -> Unit,
    onLocalDownloadHere: () -> Unit,
    onClearMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    fun handleBrowserBack() {
        when (filesUi.screen) {
            FilesScreenPage.DOWNLOAD_REMOTE,
            FilesScreenPage.UPLOAD_REMOTE,
            -> if (remoteState.parentPath() != null) onRemoteUp() else onBack()

            FilesScreenPage.DOWNLOAD_LOCAL,
            FilesScreenPage.UPLOAD_LOCAL,
            -> if (localFilesUi.stack.size > 1 && !localFilesUi.permissionPrompt) {
                onLocalUp()
            } else {
                onBack()
            }

            FilesScreenPage.HOME, FilesScreenPage.QUEUE -> onBack()
        }
    }
    BackHandler(
        enabled = !filesUi.pathEditorOpen && !filesUi.clearHistoryConfirm,
        onBack = ::handleBrowserBack,
    )
    val message = filesUi.error ?: filesUi.notice
    var toastText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) {
        if (message != null) {
            toastText = message
            delay(2400)
            onClearMessage()
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val pathFocus = remember { FocusRequester() }
    LaunchedEffect(filesUi.pathEditorOpen) {
        if (filesUi.pathEditorOpen) {
            delay(120)
            runCatching { pathFocus.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }
    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(
            color = LumaColors.Text,
            fontSize = 10.sp,
        ),
    ) {
    Box(
        modifier
            .fillMaxSize()
            .background(LumaColors.Bg)
            .onPreviewKeyEvent { event ->
                // Dialogs own their own Back/B handling and focus trap.
                if (filesUi.pathEditorOpen || filesUi.clearHistoryConfirm) return@onPreviewKeyEvent false
                if (event.key == Key.ButtonB || event.key == Key.Back || event.key == Key.Escape) {
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                        handleBrowserBack()
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        AnimatedContent(
            targetState = filesUi.screen,
            modifier = Modifier.fillMaxSize(),
            contentKey = { it },
            transitionSpec = {
                val direction = when {
                    initialState == FilesScreenPage.HOME -> 1
                    targetState == FilesScreenPage.HOME -> -1
                    initialState == FilesScreenPage.DOWNLOAD_REMOTE &&
                        targetState == FilesScreenPage.DOWNLOAD_LOCAL -> 1

                    initialState == FilesScreenPage.DOWNLOAD_LOCAL &&
                        targetState == FilesScreenPage.DOWNLOAD_REMOTE -> -1

                    initialState == FilesScreenPage.UPLOAD_LOCAL &&
                        targetState == FilesScreenPage.UPLOAD_REMOTE -> 1

                    initialState == FilesScreenPage.UPLOAD_REMOTE &&
                        targetState == FilesScreenPage.UPLOAD_LOCAL -> -1

                    targetState == FilesScreenPage.QUEUE -> 1
                    else -> -1
                }
                (
                    fadeIn(tween(130)) +
                        slideInHorizontally(tween(LumaMotion.PageIn)) { full ->
                            if (direction > 0) full / 12 else -full / 12
                        }
                    ).togetherWith(
                    fadeOut(tween(LumaMotion.PageOut)) +
                        slideOutHorizontally(tween(110)) { full ->
                            if (direction > 0) -full / 18 else full / 18
                        },
                ).using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.TopStart,
            label = "transfer-flow-page",
        ) { screen ->
            when (screen) {
                FilesScreenPage.HOME -> FlowHomePage(
                    deviceName = deviceName,
                    tasks = tasks,
                    history = history,
                    onOpenQueue = onOpenQueue,
                    onDownload = onStartRemoteDownload,
                    onUpload = onStartLocalUpload,
                )

                FilesScreenPage.QUEUE -> FlowQueuePage(
                    filesUi = filesUi,
                    deviceName = deviceName,
                    tasks = tasks,
                    history = history,
                    onBack = onBack,
                    onCancelTask = onCancelTask,
                    onPauseTask = onPauseTask,
                    onResumeTask = onResumeTask,
                    onRetryHistory = onRetryHistory,
                    onDeleteHistory = onDeleteHistory,
                    onOpenHistory = onOpenHistory,
                    onRequestClearHistory = { filesUi.clearHistoryConfirm = true },
                )

                FilesScreenPage.DOWNLOAD_REMOTE -> RemoteBrowserPage(
                    filesUi = filesUi,
                    remoteState = remoteState,
                    deviceName = deviceName,
                    downloadMode = true,
                    onBack = onBack,
                    onDrive = onRemoteDrive,
                    onUp = onRemoteUp,
                    onRefresh = onRemoteRefresh,
                    onOpenPathEditor = onOpenPathEditor,
                    onOpenFolder = onOpenRemoteFolder,
                    onTogglePick = onToggleRemotePick,
                    onNext = onRemoteNext,
                )

                FilesScreenPage.DOWNLOAD_LOCAL -> LocalBrowserPage(
                    filesUi = filesUi,
                    localState = localFilesUi,
                    uploadMode = false,
                    onBack = onBack,
                    onRequestPermission = onRequestPermission,
                    onSelectVolume = onSelectLocalVolume,
                    onUp = onLocalUp,
                    onRefresh = onLocalRefresh,
                    onOpenEntry = onOpenLocalEntry,
                    onNext = onLocalDownloadHere,
                )

                FilesScreenPage.UPLOAD_LOCAL -> LocalBrowserPage(
                    filesUi = filesUi,
                    localState = localFilesUi,
                    uploadMode = true,
                    onBack = onBack,
                    onRequestPermission = onRequestPermission,
                    onSelectVolume = onSelectLocalVolume,
                    onUp = onLocalUp,
                    onRefresh = onLocalRefresh,
                    onOpenEntry = onOpenLocalEntry,
                    onNext = onLocalNext,
                )

                FilesScreenPage.UPLOAD_REMOTE -> RemoteBrowserPage(
                    filesUi = filesUi,
                    remoteState = remoteState,
                    deviceName = deviceName,
                    downloadMode = false,
                    onBack = onBack,
                    onDrive = onRemoteDrive,
                    onUp = onRemoteUp,
                    onRefresh = onRemoteRefresh,
                    onOpenPathEditor = onOpenPathEditor,
                    onOpenFolder = onOpenRemoteFolder,
                    onTogglePick = onToggleRemotePick,
                    onNext = onRemoteUploadHere,
                )
            }
        }

        AnimatedVisibility(
            visible = filesUi.pathEditorOpen,
            enter = fadeIn(tween(LumaMotion.ValueIn)),
            exit = fadeOut(tween(LumaMotion.ValueOut)),
        ) {
            FlowPathDialog(
                filesUi = filesUi,
                focusRequester = pathFocus,
                onConfirm = onConfirmPath,
                onDismiss = onClosePathEditor,
            )
        }

        AnimatedVisibility(
            visible = filesUi.clearHistoryConfirm,
            enter = fadeIn(tween(LumaMotion.ValueIn)),
            exit = fadeOut(tween(LumaMotion.ValueOut)),
        ) {
            FlowConfirmDialog(
                title = "清空历史记录？",
                body = "将删除最近传输记录，不会删除已下载的文件。",
                confirmLabel = "清空",
                onConfirm = onClearHistory,
                onDismiss = { filesUi.clearHistoryConfirm = false },
            )
        }

        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(150)) + slideInVertically(tween(150)) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        ) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(LumaColors.Surface2.copy(alpha = 0.97f))
                    .border(1.dp, LumaColors.OutlineStrong, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.5.dp),
            ) {
                Text(
                    toastText.orEmpty(),
                    fontSize = 9.5.sp,
                    color = LumaColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    }
}

@Composable
internal fun FlowTopBar(
    title: String,
    sub: String,
    onBack: (() -> Unit)?,
    trailing: @Composable () -> Unit = {},
) {
    val outlineColor = LumaColors.Outline
    Row(
        Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(LumaColors.Surface1)
            .drawBehind {
                drawLine(
                    color = outlineColor,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            FlowIconButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
                size = 26.dp,
                iconSize = 14.dp,
                cornerRadius = 5.dp,
            )
            Spacer(Modifier.width(4.dp))
        }
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                title,
                fontSize = 15.sp,
                lineHeight = 16.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = LumaColors.Text,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                sub,
                fontSize = 8.5.sp,
                lineHeight = 11.sp,
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .alignByBaseline()
                    .padding(bottom = 1.dp),
            )
        }
        trailing()
    }
}

@Composable
internal fun FlowIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 26.dp,
    iconSize: Dp = 13.dp,
    cornerRadius: Dp = 5.dp,
    tint: Color = LumaColors.Secondary,
) {
    LumaFocusable(
        onClick = onClick,
        modifier = modifier.size(size),
        cornerRadius = cornerRadius,
        enabled = enabled,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cornerRadius))
                .background(if (enabled) Color.Transparent else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else LumaColors.Tertiary.copy(alpha = 0.45f),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
internal fun FlowStepPills(
    firstActive: Boolean,
    firstDone: Boolean,
    firstLabel: String,
    secondLabel: String,
    secondActive: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FlowStepPill(firstActive, firstDone, "1", firstLabel)
        Box(
            Modifier
                .padding(horizontal = 5.dp)
                .width(13.dp)
                .height(1.dp)
                .background(LumaColors.Outline),
        )
        FlowStepPill(secondActive, false, "2", secondLabel)
    }
}

@Composable
private fun FlowStepPill(active: Boolean, done: Boolean, number: String, label: String) {
    val border = when {
        active -> FlowAccentLine
        done -> FlowSuccessLine
        else -> LumaColors.Outline
    }
    val bg = when {
        active -> FlowAccentSoft
        else -> LumaColors.Surface2
    }
    val textColor = when {
        active -> LumaColors.Accent
        done -> LumaColors.Success
        else -> LumaColors.Tertiary
    }
    Row(
        Modifier
            .height(20.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(13.dp)
                .clip(CircleShape)
                .background(
                    when {
                        active -> LumaColors.Accent
                        done -> LumaColors.Success.copy(alpha = 0.16f)
                        else -> LumaColors.Surface3
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = LumaColors.Success,
                    modifier = Modifier.size(8.dp),
                )
            } else {
                Text(
                    number,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (active) LumaColors.OnAccent else LumaColors.Secondary,
                )
            }
        }
        Spacer(Modifier.width(4.5.dp))
        Text(label, fontSize = 8.sp, color = textColor, maxLines = 1)
    }
}

@Composable
internal fun FlowHomePage(
    deviceName: String,
    tasks: List<TransferTask>,
    history: List<TransferHistoryItem>,
    onOpenQueue: () -> Unit,
    onDownload: () -> Unit,
    onUpload: () -> Unit,
) {
    val active = tasks.firstOrNull { it.status == QueueTaskStatus.ACTIVE }
    val waiting = tasks.count { it.status == QueueTaskStatus.WAITING }
    val completed = history.count { it.status == TransferHistoryStatus.COMPLETED }
    val queueFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(40)
        runCatching { queueFocus.requestFocus() }
    }
    Column(Modifier.fillMaxSize().background(LumaColors.Bg)) {
        FlowTopBar(title = "文件传输", sub = "$deviceName · 已连接", onBack = null) {
            Row(
                Modifier
                    .height(20.dp)
                    .clip(CircleShape)
                    .background(LumaColors.Surface2)
                    .border(1.dp, LumaColors.Outline, CircleShape)
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(LumaColors.Success),
                )
                Spacer(Modifier.width(4.dp))
                Text("上屏只读 · 下屏操作", fontSize = 8.sp, color = LumaColors.Tertiary)
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 11.dp),
        ) {
            Text(
                "FILE TRANSFER",
                fontSize = 7.5.sp,
                letterSpacing = 1.5.sp,
                color = LumaColors.Accent,
                fontWeight = FontWeight.Medium,
            )
            Text(
                "选择要做什么",
                fontSize = 19.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = LumaColors.Text,
                modifier = Modifier.padding(top = 3.dp, bottom = 2.dp),
            )
            Text(
                "从上屏查看流程与进度，所有操作在下屏点按完成。",
                fontSize = 9.sp,
                color = LumaColors.Secondary,
            )
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QueueLaunchCard(
                    active = active,
                    waiting = waiting,
                    queueCount = tasks.size,
                    historyCount = history.size,
                    completedCount = completed,
                    onClick = onOpenQueue,
                    focusRequester = queueFocus,
                    modifier = Modifier.fillMaxWidth().height(114.dp),
                )
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HalfLaunchCard(
                        title = "从远程下载",
                        desc = "浏览电脑上的文件夹，多选或单选需要的文件，保存到本机存储、SD 卡或 U 盘。",
                        steps = "1 远程选文件  →  2 本机选位置",
                        action = "开始",
                        icon = Icons.Outlined.Download,
                        onClick = onDownload,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    HalfLaunchCard(
                        title = "从本地上传",
                        desc = "在本机选择文件，再浏览电脑目录，把文件上传到指定文件夹。",
                        steps = "1 本机选文件  →  2 远程选目录",
                        action = "开始",
                        icon = Icons.Outlined.Upload,
                        onClick = onUpload,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                "点按卡片进入 · 上屏只读 · 下屏触摸操作",
                fontSize = 7.5.sp,
                color = LumaColors.Tertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun QueueLaunchCard(
    active: TransferTask?,
    waiting: Int,
    queueCount: Int,
    historyCount: Int,
    completedCount: Int,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    LumaFocusable(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 8.dp,
        focusRequester = focusRequester,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(LumaColors.Surface2, LumaColors.Surface1),
                        start = Offset(0f, 0f),
                        end = Offset(900f, 600f),
                    ),
                )
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp)),
        ) {
            // Thin accent line along the top edge, fading to transparent on the right.
            Box(
                Modifier
                    .padding(horizontal = 13.dp)
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(LumaColors.Accent.copy(alpha = 0.8f), Color.Transparent),
                        ),
                    ),
            )
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                FlowIconTile(
                    icon = Icons.Outlined.Queue,
                    size = 38.dp,
                    corner = 9.dp,
                    iconSize = 20.dp,
                    accent = true,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "传输队列 / 历史",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LumaColors.Text,
                        )
                        Spacer(Modifier.width(6.dp))
                        if (active != null) {
                            FlowBadge("1 个进行中", accent = true)
                        } else {
                            FlowBadge("队列空闲", accent = false)
                        }
                    }
                    Text(
                        if (active != null) {
                            "${active.name} · ${if (active.direction == TransferDirection.UPLOAD) "上传" else "下载"}中，另有 $waiting 个等待"
                        } else {
                            "当前没有传输任务，选择下方功能开始"
                        },
                        fontSize = 9.sp,
                        color = LumaColors.Secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.5.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FlowBadge("队列 $queueCount", accent = false, muted = true)
                        Spacer(Modifier.width(5.dp))
                        FlowBadge("历史 $historyCount · 完成 $completedCount", accent = false, good = true)
                        Spacer(Modifier.weight(1f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "打开",
                                fontSize = 9.5.sp,
                                color = LumaColors.Accent,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(3.dp))
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = null,
                                tint = LumaColors.Accent,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                QueueLivePanel(
                    active = active,
                    modifier = Modifier.width(210.dp).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun QueueLivePanel(active: TransferTask?, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(7.dp))
            .background(LumaColors.Bg.copy(alpha = 0.45f))
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (active != null) {
            val percent = (active.progress * 100f).toInt().coerceIn(0, 100)
            val progress by animateFloatAsState(
                targetValue = active.progress.coerceIn(0f, 1f),
                animationSpec = tween(300),
                label = "home-queue-progress",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (active.direction == TransferDirection.UPLOAD) Icons.Outlined.Upload else Icons.Outlined.Download,
                    contentDescription = null,
                    tint = LumaColors.Accent,
                    modifier = Modifier.size(10.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    active.name,
                    fontSize = 8.5.sp,
                    color = LumaColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "$percent%",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = LumaColors.Text,
                )
            }
            Spacer(Modifier.height(4.dp))
            FlowProgressBar(progress = progress, height = 4.dp)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (active.direction == TransferDirection.UPLOAD) "上传到 " else "保存到 ") +
                        active.targetPath,
                    fontSize = 7.sp,
                    color = LumaColors.Tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val speed = formatTransferSpeed(active.speedBytesPerSec)
                if (speed.isNotEmpty()) {
                    Spacer(Modifier.width(5.dp))
                    Text(speed, fontSize = 7.sp, color = LumaColors.Tertiary, maxLines = 1)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Queue,
                    contentDescription = null,
                    tint = LumaColors.Secondary,
                    modifier = Modifier.size(10.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text("队列空闲", fontSize = 8.5.sp, color = LumaColors.Secondary)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "从远程下载或从本地上传开始任务",
                fontSize = 7.sp,
                color = LumaColors.Tertiary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HalfLaunchCard(
    title: String,
    desc: String,
    steps: String,
    action: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LumaFocusable(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 8.dp,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(LumaColors.Surface2, LumaColors.Surface1),
                        start = Offset(0f, 0f),
                        end = Offset(800f, 700f),
                    ),
                )
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
        ) {
            FlowIconTile(
                icon = icon,
                size = 38.dp,
                corner = 9.dp,
                iconSize = 19.dp,
                accent = true,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                title,
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = LumaColors.Text,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                desc,
                fontSize = 9.5.sp,
                lineHeight = 13.5.sp,
                color = LumaColors.Secondary,
                modifier = Modifier.fillMaxWidth(0.92f),
            )
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(top = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    steps,
                    fontSize = 8.sp,
                    color = LumaColors.Tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    action,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = LumaColors.Accent,
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = LumaColors.Accent,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
internal fun FlowIconTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    corner: Dp = 9.dp,
    iconSize: Dp = 19.dp,
    accent: Boolean = true,
    tint: Color? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(if (accent) FlowAccentSoft else LumaColors.Surface2)
            .border(1.dp, if (accent) FlowAccentLine else LumaColors.Outline, RoundedCornerShape(corner)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint ?: if (accent) LumaColors.Accent else LumaColors.Secondary,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun FlowBadge(
    text: String,
    accent: Boolean,
    muted: Boolean = false,
    good: Boolean = false,
) {
    val border = when {
        good -> FlowSuccessLine
        accent -> FlowAccentLine
        else -> LumaColors.Outline
    }
    val bg = when {
        good -> LumaColors.Success.copy(alpha = 0.10f)
        accent -> FlowAccentSoft
        else -> LumaColors.Surface2
    }
    val color = when {
        good -> LumaColors.Success
        accent -> LumaColors.Accent
        muted -> LumaColors.Secondary
        else -> LumaColors.Secondary
    }
    Box(
        Modifier
            .height(14.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 7.5.sp,
            fontWeight = if (accent) FontWeight.Medium else FontWeight.Normal,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
internal fun FlowProgressBar(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(LumaMotion.Select),
        label = "flow-progress",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(LumaColors.Surface4),
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .fillMaxHeight()
                .clip(RoundedCornerShape(height / 2))
                .background(LumaColors.Accent),
        )
    }
}

@Composable
internal fun FlowButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    ghost: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 25.dp,
    fontSize: Float = 9.5f,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    cornerRadius: Dp = 5.5.dp,
    focusRequester: FocusRequester? = null,
) {
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> LumaColors.Surface2
            primary -> LumaColors.Accent
            danger -> FlowDangerSoft
            ghost -> Color.Transparent
            else -> LumaColors.Surface2
        },
        animationSpec = tween(LumaMotion.Select),
        label = "flow-btn-bg",
    )
    val border by animateColorAsState(
        targetValue = when {
            !enabled -> LumaColors.Outline
            primary -> LumaColors.Accent
            danger -> FlowDangerLine
            else -> LumaColors.Outline
        },
        animationSpec = tween(LumaMotion.Select),
        label = "flow-btn-border",
    )
    val fg by animateColorAsState(
        targetValue = when {
            !enabled -> LumaColors.Tertiary.copy(alpha = 0.5f)
            primary -> LumaColors.OnAccent
            danger -> LumaColors.Error
            else -> LumaColors.Text
        },
        animationSpec = tween(LumaMotion.Select),
        label = "flow-btn-fg",
    )
    LumaFocusable(
        onClick = onClick,
        modifier = modifier.height(height),
        cornerRadius = cornerRadius,
        enabled = enabled,
        focusRequester = focusRequester,
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(cornerRadius))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(cornerRadius))
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(9.dp))
                Spacer(Modifier.width(3.dp))
            }
            Text(
                label,
                fontSize = fontSize.sp,
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun FlowQueuePage(
    filesUi: FilesUiState,
    deviceName: String,
    tasks: List<TransferTask>,
    history: List<TransferHistoryItem>,
    onBack: () -> Unit,
    onCancelTask: (TransferTask) -> Unit,
    onPauseTask: (TransferTask) -> Unit = {},
    onResumeTask: (TransferTask) -> Unit = {},
    onRetryHistory: (TransferHistoryItem) -> Unit,
    onDeleteHistory: (TransferHistoryItem) -> Unit,
    onOpenHistory: (TransferHistoryItem) -> Unit,
    onRequestClearHistory: () -> Unit,
) {
    val active = tasks.firstOrNull {
        it.status == QueueTaskStatus.ACTIVE || it.status == QueueTaskStatus.PAUSED
    }
    val tabsFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(40)
        runCatching { if (filesUi.queueTab == FilesQueueTab.QUEUE) tabsFocus.requestFocus() }
    }
    Column(Modifier.fillMaxSize().background(LumaColors.Bg)) {
        FlowTopBar(
            title = "传输队列 / 历史",
            sub = "$deviceName · 已连接",
            onBack = onBack,
        ) {
            Row(
                Modifier
                    .height(20.dp)
                    .clip(CircleShape)
                    .background(LumaColors.Surface2)
                    .border(1.dp, LumaColors.Outline, CircleShape)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (active != null) {
                    Text("${tasks.size}", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = LumaColors.Text)
                    Text(" 项队列 · ", fontSize = 8.5.sp, color = LumaColors.Secondary)
                    Text("${history.size}", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = LumaColors.Text)
                    Text(" 条历史", fontSize = 8.5.sp, color = LumaColors.Secondary)
                } else {
                    Text("队列空闲 · ", fontSize = 8.5.sp, color = LumaColors.Secondary)
                    Text("${history.size}", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = LumaColors.Text)
                    Text(" 条历史", fontSize = 8.5.sp, color = LumaColors.Secondary)
                }
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 11.dp, end = 11.dp, top = 9.dp, bottom = 7.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(LumaColors.Surface2)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    QueueTabButton(
                        label = "队列",
                        count = tasks.size,
                        active = filesUi.queueTab == FilesQueueTab.QUEUE,
                        onClick = { filesUi.queueTab = FilesQueueTab.QUEUE },
                        focusRequester = tabsFocus,
                    )
                    QueueTabButton(
                        label = "历史",
                        count = history.size,
                        active = filesUi.queueTab == FilesQueueTab.HISTORY,
                        onClick = { filesUi.queueTab = FilesQueueTab.HISTORY },
                    )
                }
                Spacer(Modifier.weight(1f))
                if (filesUi.queueTab == FilesQueueTab.HISTORY) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilesHistoryFilter.entries.forEach { filter ->
                            FlowSmallButton(
                                label = filter.label,
                                active = filesUi.historyFilter == filter,
                                onClick = { filesUi.historyFilter = filter },
                                modifier = Modifier.padding(start = 3.dp),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        FlowButton(
                            label = "清空历史",
                            onClick = onRequestClearHistory,
                            danger = true,
                            enabled = history.isNotEmpty(),
                            height = 19.dp,
                            fontSize = 7.5f,
                            icon = Icons.Outlined.Delete,
                            cornerRadius = 4.dp,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                } else {
                    Text(
                        "同一时间只执行一个任务，其余按顺序等待",
                        fontSize = 7.5.sp,
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = filesUi.queueTab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        (
                            fadeIn(tween(LumaMotion.TabIn)) +
                                slideInHorizontally(tween(LumaMotion.TabIn)) { it / 30 }
                            ).togetherWith(
                            fadeOut(tween(LumaMotion.TabOut)) +
                                slideOutHorizontally(tween(LumaMotion.TabOut)) { -it / 40 },
                        ).using(SizeTransform(clip = false))
                    },
                    label = "queue-tab",
                ) { tab ->
                    if (tab == FilesQueueTab.QUEUE) {
                        QueueTaskList(
                            tasks = tasks,
                            onCancelTask = onCancelTask,
                            onPauseTask = onPauseTask,
                            onResumeTask = onResumeTask,
                        )
                    } else {
                        val filtered = when (filesUi.historyFilter) {
                            FilesHistoryFilter.ALL -> history
                            FilesHistoryFilter.COMPLETED ->
                                history.filter { it.status == TransferHistoryStatus.COMPLETED }

                            FilesHistoryFilter.FAILED ->
                                history.filter { it.status != TransferHistoryStatus.COMPLETED }
                        }
                        HistoryList(
                            items = filtered,
                            onRetry = onRetryHistory,
                            onDelete = onDeleteHistory,
                            onOpen = onOpenHistory,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (filesUi.queueTab == FilesQueueTab.QUEUE) {
                    "取消会立即停止当前传输并记入历史 · 上屏只读显示当前进度"
                } else {
                    "历史记录保存最近记录 · 重启应用后仍保留"
                },
                fontSize = 7.5.sp,
                color = LumaColors.Tertiary,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun QueueTabButton(
    label: String,
    count: Int,
    active: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    val bg by animateColorAsState(
        targetValue = if (active) FlowAccentSoft else Color.Transparent,
        animationSpec = tween(LumaMotion.Select),
        label = "queue-tab-bg",
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) LumaColors.Accent else LumaColors.Secondary,
        animationSpec = tween(LumaMotion.Select),
        label = "queue-tab-label",
    )
    val countColor by animateColorAsState(
        targetValue = if (active) LumaColors.Accent else LumaColors.Tertiary,
        animationSpec = tween(LumaMotion.Select),
        label = "queue-tab-count",
    )
    LumaFocusable(
        onClick = onClick,
        modifier = Modifier.height(23.dp),
        cornerRadius = 4.5.dp,
        focusRequester = focusRequester,
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.5.dp))
                .background(bg)
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                fontSize = 9.5.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = labelColor,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "$count",
                fontSize = 7.5.sp,
                fontFamily = FontFamily.Monospace,
                color = countColor,
            )
        }
    }
}

@Composable
internal fun FlowSmallButton(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    danger: Boolean = false,
) {
    LumaFocusable(
        onClick = onClick,
        modifier = modifier.height(19.dp),
        cornerRadius = 4.dp,
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(
                    when {
                        active -> LumaColors.Surface2
                        danger -> FlowDangerSoft
                        else -> Color.Transparent
                    },
                )
                .border(
                    1.dp,
                    when {
                        active -> LumaColors.Outline
                        danger -> FlowDangerLine
                        else -> Color.Transparent
                    },
                    RoundedCornerShape(4.dp),
                )
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (danger) LumaColors.Error else LumaColors.Secondary,
                    modifier = Modifier.size(9.dp),
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                label,
                fontSize = 7.5.sp,
                color = when {
                    danger -> LumaColors.Error
                    active -> LumaColors.Text
                    else -> LumaColors.Tertiary
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QueueTaskList(
    tasks: List<TransferTask>,
    onCancelTask: (TransferTask) -> Unit,
    onPauseTask: (TransferTask) -> Unit = {},
    onResumeTask: (TransferTask) -> Unit = {},
) {
    if (tasks.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            FlowEmptyCard(
                icon = Icons.Outlined.Queue,
                title = "队列为空",
                subtitle = "返回首页，从远程下载或从本地上传开始新任务",
            )
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        contentPadding = PaddingValues(end = 2.dp),
    ) {
        items(tasks, key = { it.id }) { task ->
            QueueTaskCard(
                task = task,
                onCancel = { onCancelTask(task) },
                onPause = { onPauseTask(task) },
                onResume = { onResumeTask(task) },
            )
        }
    }
}

@Composable
private fun QueueTaskCard(
    task: TransferTask,
    onCancel: () -> Unit,
    onPause: () -> Unit = {},
    onResume: () -> Unit = {},
) {
    val active = task.status == QueueTaskStatus.ACTIVE
    val paused = task.status == QueueTaskStatus.PAUSED
    val running = active || paused
    val border = if (running) FlowAccentLine else LumaColors.Outline
    val bg = if (running) {
        Brush.linearGradient(
            listOf(LumaColors.Surface2, LumaColors.Surface1),
            start = Offset(0f, 0f),
            end = Offset(1000f, 500f),
        )
    } else {
        Brush.linearGradient(
            listOf(LumaColors.Surface1, LumaColors.Surface1),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(7.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(LumaColors.Surface2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (task.direction == TransferDirection.UPLOAD) Icons.Outlined.Upload else Icons.Outlined.Download,
                    contentDescription = null,
                    tint = if (running) LumaColors.Accent else LumaColors.Secondary,
                    modifier = Modifier.size(12.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        task.name,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LumaColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    FlowTag(
                        "${if (task.direction == TransferDirection.UPLOAD) "上传" else "下载"} · " +
                            if (task.itemType == TransferItemType.FOLDER) "文件夹" else "文件",
                    )
                }
                Text(
                    (if (task.direction == TransferDirection.UPLOAD) "上传到 " else "保存到 ") +
                        task.targetPath,
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    color = LumaColors.Tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            if (paused) {
                Text("已暂停", fontSize = 8.sp, color = LumaColors.Warning)
            } else if (active) {
                val percent = (task.progress * 100f).toInt().coerceIn(0, 100)
                Text(
                    "$percent%",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = LumaColors.Accent,
                )
            } else {
                Text("等待中", fontSize = 8.sp, color = LumaColors.Tertiary)
            }
        }
        if (running) {
            val progress by animateFloatAsState(
                targetValue = task.progress.coerceIn(0f, 1f),
                animationSpec = tween(300),
                label = "queue-progress",
            )
            FlowProgressBar(progress = progress, height = 4.dp)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val total = task.size.coerceAtLeast(0L)
                val done = if (total > 0L) task.done.coerceIn(0L, total) else task.done.coerceAtLeast(0L)
                val speed = formatTransferSpeed(task.speedBytesPerSec)
                val statusText = if (total > 0L) {
                    "${formatTransferSize(done)} / ${formatTransferSize(total)}" +
                        if (speed.isNotEmpty()) " · $speed" else ""
                } else {
                    task.message ?: "准备中"
                }
                Text(
                    if (paused) "已暂停 · $statusText" else statusText,
                    fontSize = 7.5.sp,
                    color = if (paused) LumaColors.Warning else LumaColors.Tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                if (paused) {
                    FlowButton(
                        label = "继续",
                        onClick = onResume,
                        primary = true,
                        height = 19.dp,
                        fontSize = 7.5f,
                        cornerRadius = 4.dp,
                    )
                    Spacer(Modifier.width(4.dp))
                } else if (active) {
                    FlowButton(
                        label = "暂停",
                        onClick = onPause,
                        height = 19.dp,
                        fontSize = 7.5f,
                        cornerRadius = 4.dp,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                FlowButton(
                    label = "取消",
                    onClick = onCancel,
                    danger = true,
                    height = 19.dp,
                    fontSize = 7.5f,
                    cornerRadius = 4.dp,
                )
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "排队中 · 前一个完成后自动开始",
                    fontSize = 7.5.sp,
                    color = LumaColors.Tertiary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                FlowButton(
                    label = "暂停",
                    onClick = onPause,
                    height = 19.dp,
                    fontSize = 7.5f,
                    cornerRadius = 4.dp,
                )
                Spacer(Modifier.width(4.dp))
                FlowButton(
                    label = "取消",
                    onClick = onCancel,
                    danger = true,
                    height = 19.dp,
                    fontSize = 7.5f,
                    cornerRadius = 4.dp,
                )
            }
        }
    }
}

@Composable
internal fun FlowTag(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(3.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(3.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 7.sp, color = LumaColors.Secondary, maxLines = 1)
    }
}

@Composable
private fun HistoryList(
    items: List<TransferHistoryItem>,
    onRetry: (TransferHistoryItem) -> Unit,
    onDelete: (TransferHistoryItem) -> Unit,
    onOpen: (TransferHistoryItem) -> Unit,
) {
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            FlowEmptyCard(
                icon = Icons.Outlined.History,
                title = "暂无历史记录",
                subtitle = "完成、失败或取消的任务会保留在这里",
            )
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        contentPadding = PaddingValues(end = 2.dp),
    ) {
        items(items, key = { it.id }) { item ->
            HistoryCard(item = item, onRetry = { onRetry(item) }, onDelete = { onDelete(item) }, onOpen = { onOpen(item) })
        }
    }
}

@Composable
private fun HistoryCard(
    item: TransferHistoryItem,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
) {
    val icon = when (item.status) {
        TransferHistoryStatus.COMPLETED -> Icons.Outlined.Check
        TransferHistoryStatus.FAILED -> Icons.Outlined.ErrorOutline
        TransferHistoryStatus.CANCELED -> Icons.Outlined.Close
    }
    val iconTint = when (item.status) {
        TransferHistoryStatus.COMPLETED -> LumaColors.Success
        TransferHistoryStatus.FAILED -> LumaColors.Error
        TransferHistoryStatus.CANCELED -> LumaColors.Tertiary
    }
    val iconBg = when (item.status) {
        TransferHistoryStatus.COMPLETED -> FlowSuccessSoft
        TransferHistoryStatus.FAILED -> LumaColors.Error.copy(alpha = 0.10f)
        TransferHistoryStatus.CANCELED -> LumaColors.Surface2
    }
    val statusLabel = when (item.status) {
        TransferHistoryStatus.COMPLETED -> "已完成"
        TransferHistoryStatus.FAILED -> "失败"
        TransferHistoryStatus.CANCELED -> "已取消"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(12.dp))
        }
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.name,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LumaColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(4.dp))
                FlowTag("${if (item.direction == TransferDirection.UPLOAD) "上传" else "下载"} · $statusLabel")
            }
            Text(
                (if (item.direction == TransferDirection.UPLOAD) "上传到 " else "保存到 ") + item.targetPath,
                fontSize = 7.5.sp,
                fontFamily = FontFamily.Monospace,
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
            Text(
                buildString {
                    append(formatHistoryTime(item.timestamp))
                    append(" · ")
                    append(formatTransferSize(item.size))
                    if (!item.message.isNullOrBlank()) {
                        append(" · ")
                        append(item.message)
                    }
                },
                fontSize = 7.sp,
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.status == TransferHistoryStatus.COMPLETED &&
                item.direction == TransferDirection.DOWNLOAD &&
                item.itemType == TransferItemType.FILE &&
                !item.openUri.isNullOrBlank()
            ) {
                FlowSmallButton(
                    label = "打开",
                    icon = Icons.Outlined.OpenInNew,
                    onClick = onOpen,
                )
                Spacer(Modifier.width(4.dp))
            }
            if (item.status != TransferHistoryStatus.COMPLETED) {
                FlowSmallButton(
                    label = "重试",
                    icon = Icons.Outlined.Refresh,
                    onClick = onRetry,
                )
                Spacer(Modifier.width(4.dp))
            }
            FlowIconButton(
                icon = Icons.Outlined.Delete,
                contentDescription = "删除记录",
                onClick = onDelete,
                size = 19.dp,
                iconSize = 9.dp,
                cornerRadius = 4.dp,
                tint = LumaColors.Secondary,
            )
        }
    }
}

@Composable
internal fun FlowEmptyCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(7.dp))
            .background(LumaColors.Surface1.copy(alpha = 0.45f))
            .dashedBorder(LumaColors.Outline, 7.dp)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = LumaColors.Tertiary, modifier = Modifier.size(20.dp))
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = LumaColors.Secondary)
        Text(subtitle, fontSize = 8.sp, color = LumaColors.Tertiary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun FlowPathDialog(
    filesUi: FilesUiState,
    focusRequester: FocusRequester,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val keys = rememberFlowKeysHint()
    val cancelFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    var focusIndex by remember { mutableStateOf(0) }
    var pathFocused by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        shown = true
        delay(45)
        runCatching { focusRequester.requestFocus() }
    }
    BackHandler(onBack = onDismiss)
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(LumaMotion.OverlayIn),
        label = "path-dialog-appear",
    )
    fun moveFocusTo(index: Int) {
        focusIndex = (index + 3) % 3
        val target = when (focusIndex) {
            1 -> cancelFocus
            2 -> confirmFocus
            else -> focusRequester
        }
        runCatching { target.requestFocus() }
    }
    Box(
        Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f * appear))
                .clickable(onClick = onDismiss),
        )
        Column(
            Modifier
                .padding(top = 8.dp)
                .widthIn(max = 500.dp)
                .fillMaxWidth(0.94f)
                .graphicsLayer {
                    alpha = appear
                    scaleX = 0.97f + 0.03f * appear
                    scaleY = 0.97f + 0.03f * appear
                }
                .heightIn(max = 250.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.OutlineStrong, RoundedCornerShape(10.dp))
                .onPreviewKeyEvent { event ->
                    when (event.key) {
                        Key.ButtonB, Key.Back, Key.Escape -> {
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.repeatCount == 0
                            ) {
                                onDismiss()
                            }
                            true
                        }

                        Key.Tab -> {
                            if (event.type == KeyEventType.KeyDown) {
                                moveFocusTo(if (event.nativeKeyEvent.isShiftPressed) focusIndex - 1 else focusIndex + 1)
                            }
                            true
                        }

                        Key.DirectionDown -> {
                            if (event.type == KeyEventType.KeyDown) moveFocusTo(focusIndex + 1)
                            true
                        }

                        Key.DirectionUp -> {
                            if (event.type == KeyEventType.KeyDown) moveFocusTo(focusIndex - 1)
                            true
                        }

                        Key.DirectionLeft, Key.DirectionRight -> {
                            if (focusIndex != 0 && event.type == KeyEventType.KeyDown) {
                                moveFocusTo(focusIndex + if (event.key == Key.DirectionRight) 1 else -1)
                            }
                            focusIndex != 0
                        }

                        else -> false
                    }
                }
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("跳转路径", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = LumaColors.Text)
            Text(
                "支持绝对路径、UNC 共享和相对路径；回车前往，返回键关闭。",
                fontSize = 8.sp,
                color = LumaColors.Tertiary,
            )
            Box(
                Modifier.fillMaxWidth().duoFocusRing(pathFocused, 7.dp, outer = true),
            ) {
            OutlinedTextField(
                value = filesUi.pathDraft,
                onValueChange = { filesUi.pathDraft = it },
                singleLine = true,
                label = { Text("远端路径", fontSize = 8.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, color = LumaColors.Text),
                shape = RoundedCornerShape(7.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = LumaColors.Text,
                    unfocusedTextColor = LumaColors.Text,
                    focusedBorderColor = LumaColors.Accent,
                    unfocusedBorderColor = LumaColors.Outline,
                    focusedLabelColor = LumaColors.Accent,
                    unfocusedLabelColor = LumaColors.Tertiary,
                    cursorColor = LumaColors.Accent,
                    focusedContainerColor = LumaColors.Surface1,
                    unfocusedContainerColor = LumaColors.Surface1,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onConfirm() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged {
                        pathFocused = it.isFocused
                        if (it.isFocused) focusIndex = 0
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                            filesUi.pathDraft.text.isNotBlank()
                        ) {
                            onConfirm()
                            true
                        } else {
                            false
                        }
                    },
            )
            }
            if (filesUi.error != null) {
                Text(filesUi.error.orEmpty(), fontSize = 8.sp, color = LumaColors.Error)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowButton(
                    label = "取消",
                    onClick = onDismiss,
                    ghost = true,
                    height = 25.dp,
                    fontSize = 9f,
                    focusRequester = cancelFocus,
                    modifier = Modifier.onFocusChanged { if (it.isFocused) focusIndex = 1 },
                )
                FlowButton(
                    label = "前往",
                    onClick = onConfirm,
                    primary = true,
                    enabled = filesUi.pathDraft.text.isNotBlank(),
                    height = 25.dp,
                    fontSize = 9f,
                    focusRequester = confirmFocus,
                    modifier = Modifier.onFocusChanged { if (it.isFocused) focusIndex = 2 },
                )
            }
            Text(keys, fontSize = 7.sp, color = LumaColors.Tertiary)
        }
    }
}

@Composable
internal fun FlowConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cancelFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    var confirmSelected by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        shown = true
        delay(45)
        runCatching { cancelFocus.requestFocus() }
    }
    BackHandler(onBack = onDismiss)
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(LumaMotion.OverlayIn),
        label = "confirm-dialog-appear",
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f * appear))
            .clickable(onClick = {})
            .onPreviewKeyEvent { event ->
                when (event.key) {
                    Key.ButtonB, Key.Back, Key.Escape -> {
                        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                            onDismiss()
                        }
                        true
                    }

                    Key.DirectionLeft, Key.DirectionRight,
                    Key.DirectionUp, Key.DirectionDown,
                    -> {
                        if (event.type == KeyEventType.KeyDown) {
                            confirmSelected = !confirmSelected
                            val target = if (confirmSelected) confirmFocus else cancelFocus
                            runCatching { target.requestFocus() }
                        }
                        true
                    }

                    Key.ButtonA, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                            if (confirmSelected) onConfirm() else onDismiss()
                        }
                        true
                    }

                    else -> false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth(0.88f)
                .graphicsLayer {
                    alpha = appear
                    scaleX = 0.97f + 0.03f * appear
                    scaleY = 0.97f + 0.03f * appear
                }
                .clip(RoundedCornerShape(10.dp))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.OutlineStrong, RoundedCornerShape(10.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = LumaColors.Text)
            Text(body, fontSize = 9.sp, lineHeight = 13.sp, color = LumaColors.Secondary)
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                FlowButton(
                    label = "取消",
                    onClick = onDismiss,
                    ghost = true,
                    height = 25.dp,
                    fontSize = 9f,
                    focusRequester = cancelFocus,
                )
                FlowButton(
                    label = confirmLabel,
                    onClick = onConfirm,
                    danger = true,
                    height = 25.dp,
                    fontSize = 9f,
                    focusRequester = confirmFocus,
                )
            }
        }
    }
}
