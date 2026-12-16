package com.sour.duoremote.ui.files

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.protocol.file.FileEntry
import com.sour.duoremote.session.FileTransferState
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaMotion
import kotlinx.coroutines.delay

private val ColSize = 53.dp
private val ColTime = 78.dp
private val ColTrail = 43.dp

internal fun remoteDriveRoot(path: String): String? {
    val trimmed = path.trim()
    if (trimmed.length >= 2 && trimmed[1] == ':' && trimmed[0].isLetter()) {
        return "${trimmed[0].uppercaseChar()}:\\"
    }
    if (trimmed.startsWith("/")) return "/"
    return null
}

private fun remoteDriveLabel(root: String): String {
    val clean = root.trimEnd('\\', '/')
    return if (clean.isEmpty()) root else clean
}

private fun pathDepth(path: String): Int {
    if (path.length == 2 && path[1] == ':') return 0
    val sep = if ('\\' in path || path.contains(':')) '\\' else '/'
    val parts = path.split(sep).filter { it.isNotBlank() }
    return parts.size
}

@Composable
internal fun RemoteBrowserPage(
    filesUi: FilesUiState,
    remoteState: FileTransferState,
    deviceName: String,
    downloadMode: Boolean,
    onBack: () -> Unit,
    onDrive: (String) -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onOpenPathEditor: () -> Unit,
    onOpenFolder: (FileEntry) -> Unit,
    onTogglePick: (FileEntry) -> Unit,
    onNext: () -> Unit,
) {
    val parent = remoteState.parentPath()
    val picks = filesUi.remotePicks
    val pending = filesUi.pendingTransfer?.takeIf { it.upload }?.items.orEmpty()
    val selectedIds = filesUi.remoteSelected
    val refreshFocus = remember { FocusRequester() }
    val drives = remember(remoteState.drives, remoteState.path) {
        val result = remoteState.drives.toMutableList()
        val root = remoteDriveRoot(remoteState.path)
        if (root != null && result.none { it.equals(root, ignoreCase = true) }) {
            result.add(0, root)
        }
        if (result.isEmpty()) result.add("C:\\")
        result.sorted()
    }
    val currentRoot = remoteDriveRoot(remoteState.path)
    val title = if (downloadMode) "从远程下载" else "从本地上传"
    val keys = rememberFlowKeysHint()
    LaunchedEffect(remoteState.path, remoteState.entries, remoteState.loading) {
        filesUi.applyPendingBackSelection(remoteState.path, remoteState.entries, remoteState.loading)
    }
    val navBack: () -> Unit = { if (parent != null) onUp() else onBack() }
    Column(Modifier.fillMaxSize().background(LumaColors.Bg)) {
        FlowTopBar(title = title, sub = "$deviceName · 已连接", onBack = navBack) {
            if (downloadMode) {
                FlowStepPills(
                    firstActive = true,
                    firstDone = false,
                    firstLabel = "选择文件",
                    secondLabel = "选择保存位置",
                    secondActive = false,
                )
            } else {
                FlowStepPills(
                    firstActive = false,
                    firstDone = true,
                    firstLabel = "选择本机文件",
                    secondLabel = "选择电脑目录",
                    secondActive = true,
                )
            }
        }
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // Left rail
            Column(
                Modifier
                    .width(111.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(LumaColors.Surface1)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp))
                    .padding(6.dp),
            ) {
                Text(
                    "位置",
                    fontSize = 7.sp,
                    letterSpacing = 0.4.sp,
                    color = LumaColors.Tertiary,
                    modifier = Modifier.padding(start = 4.dp, top = 3.dp, bottom = 1.dp),
                )
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    drives.forEachIndexed { index, drive ->
                        RemoteRailItem(
                            label = remoteDriveLabel(drive),
                            detail = if (remoteDriveLabel(drive).equals("C:", true)) "本地磁盘" else "磁盘",
                            active = currentRoot != null && drive.equals(currentRoot, ignoreCase = true),
                            icon = Icons.Outlined.Storage,
                            onClick = { onDrive(drive) },
                            focusRequester = null,
                        )
                    }
                    RemoteRailItem(
                        label = "跳转路径",
                        detail = "输入绝对路径",
                        active = false,
                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        onClick = onOpenPathEditor,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(LumaColors.Surface2)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(5.dp))
                        .padding(6.dp),
                ) {
                    val count = if (downloadMode) picks.size else pending.size
                    val size = (if (downloadMode) picks else pending).sumOf { it.size.coerceAtLeast(0L) }
                    Text(
                        if (downloadMode) "已选项目" else "待上传",
                        fontSize = 7.sp,
                        letterSpacing = 0.3.sp,
                        color = LumaColors.Tertiary,
                    )
                    Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            "$count",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LumaColors.Accent,
                        )
                        Text(
                            " 项" + if (count > 0) " · ${formatTransferSize(size)}" else "",
                            fontSize = 8.5.sp,
                            color = LumaColors.Text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            // Middle
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                FlowPathBar(
                    path = remoteState.path,
                    parentEnabled = parent != null,
                    loading = remoteState.loading,
                    onUp = onUp,
                    onRefresh = onRefresh,
                    refreshFocus = refreshFocus,
                )
                if (!downloadMode) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(FlowAccentSoft)
                            .border(1.dp, FlowAccentLine, RoundedCornerShape(5.dp))
                            .padding(horizontal = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Upload,
                            contentDescription = null,
                            tint = LumaColors.Accent,
                            modifier = Modifier.size(10.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "当前文件夹将作为上传目标 · 点击文件夹可继续进入",
                            fontSize = 8.sp,
                            color = LumaColors.Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(LumaColors.Surface1)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp)),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        ListHeader()
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            AnimatedContent(
                                targetState = FlowRemoteListPage(
                                    path = remoteState.path,
                                    entries = remoteState.entries,
                                    loading = remoteState.loading,
                                    error = remoteState.error,
                                ),
                                contentKey = { it.path },
                                modifier = Modifier.fillMaxSize(),
                                transitionSpec = {
                                    val forward = pathDepth(targetState.path) >= pathDepth(initialState.path)
                                    val dir = if (forward) 1 else -1
                                    (
                                        fadeIn(tween(150)) +
                                            slideInHorizontally(tween(LumaMotion.PageIn)) { full ->
                                                if (dir > 0) full / 8 else -full / 8
                                            }
                                        ).togetherWith(
                                        fadeOut(tween(LumaMotion.PageOut)) +
                                            slideOutHorizontally(tween(110)) { full ->
                                                if (dir > 0) -full / 14 else full / 14
                                            },
                                    ).using(SizeTransform(clip = false))
                                },
                                label = "remote-list-page",
                            ) { page ->
                                RemoteListContent(
                                    page = page,
                                    filesUi = filesUi,
                                    downloadMode = downloadMode,
                                    selectedIds = selectedIds,
                                    onOpenFolder = onOpenFolder,
                                    onTogglePick = onTogglePick,
                                    onRefresh = onRefresh,
                                    refreshFocus = refreshFocus,
                                )
                            }
                        }
                    }
                }
            }
            // Right detail
            Column(
                Modifier
                    .width(161.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(LumaColors.Surface1)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (downloadMode) {
                    val hasFile = picks.any { !it.isDirectory }
                    val totalSize = picks.sumOf { it.size.coerceAtLeast(0L) }
                    Column {
                        Text("已选项目", fontSize = 7.sp, letterSpacing = 0.4.sp, color = LumaColors.Tertiary)
                        Text(
                            "${picks.size} 项",
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LumaColors.Text,
                        )
                        Text(
                            (if (hasFile && picks.isNotEmpty()) "共 ${formatTransferSize(totalSize)} · " else "") +
                                "下一步选择保存位置",
                            fontSize = 8.sp,
                            color = LumaColors.Secondary,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (picks.isEmpty()) {
                            EmptySelBox(
                                icon = Icons.Outlined.Check,
                                text = "勾选文件或文件夹加入下载列表\n可多选，跨文件夹保留",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(end = 1.dp),
                            ) {
                                itemsIndexed(picks, key = { _, pick -> pick.path }) { _, pick ->
                                    PickRow(
                                        name = pick.name,
                                        isDirectory = pick.isDirectory,
                                        size = pick.size,
                                        onRemove = { filesUi.removeRemotePick(pick.path) },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column {
                        Text("上传到", fontSize = 7.sp, letterSpacing = 0.4.sp, color = LumaColors.Tertiary)
                        Text(
                            remoteState.path,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LumaColors.Text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                        Text(
                            "此文件夹将接收 ${pending.size} 项本机选择",
                            fontSize = 8.sp,
                            color = LumaColors.Secondary,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(LumaColors.Surface2)
                            .border(1.dp, LumaColors.Outline, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    ) {
                        Text(
                            remoteState.path,
                            fontSize = 8.sp,
                            lineHeight = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = LumaColors.Text,
                        )
                    }
                    Text(
                        "待上传内容 · ${formatTransferSize(pending.sumOf { it.size.coerceAtLeast(0L) })}",
                        fontSize = 7.sp,
                        color = LumaColors.Tertiary,
                    )
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (pending.isEmpty()) {
                            EmptySelBox(
                                icon = Icons.Outlined.Upload,
                                text = "没有待上传文件\n返回上一步重新选择",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(end = 1.dp),
                            ) {
                                itemsIndexed(pending, key = { _, pick -> pick.path }) { _, pick ->
                                    PickRow(
                                        name = pick.name,
                                        isDirectory = pick.isDirectory,
                                        size = pick.size,
                                        onRemove = null,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // Bottom flow bar
        Row(
            Modifier
                .fillMaxWidth()
                .height(39.dp)
                .background(LumaColors.Surface1)
                .border(0.5.dp, LumaColors.Outline)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowButton(
                label = if (downloadMode) "取消" else "上一步：重新选择文件",
                onClick = onBack,
                ghost = true,
                height = 25.dp,
                fontSize = 9.5f,
                cornerRadius = 5.5.dp,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                keys,
                fontSize = 7.5.sp,
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(7.dp))
            val count = if (downloadMode) picks.size else pending.size
            FlowButton(
                label = if (downloadMode) {
                    "下一步：选择保存位置" + if (count > 0) " ($count)" else ""
                } else {
                    "上传到此文件夹" + if (count > 0) " ($count)" else ""
                },
                onClick = onNext,
                primary = true,
                enabled = count > 0,
                height = 25.dp,
                fontSize = 9.5f,
                cornerRadius = 5.5.dp,
            )
        }
    }
}

private data class FlowRemoteListPage(
    val path: String,
    val entries: List<FileEntry>,
    val loading: Boolean,
    val error: String?,
)

@Composable
private fun RemoteListContent(
    page: FlowRemoteListPage,
    filesUi: FilesUiState,
    downloadMode: Boolean,
    selectedIds: Map<String, TransferPick>,
    onOpenFolder: (FileEntry) -> Unit,
    onTogglePick: (FileEntry) -> Unit,
    onRefresh: () -> Unit,
    refreshFocus: FocusRequester,
) {
    val listState = rememberLazyListState()
    val rowFocus = remember(page.path, page.entries.size) {
        List(page.entries.size) { FocusRequester() }
    }
    var focusedPath by remember(page.path) { mutableStateOf<String?>(null) }
    LaunchedEffect(page.path, page.entries, page.loading) {
        if (page.loading) return@LaunchedEffect
        filesUi.applyPendingBackSelection(page.path, page.entries, false)
        val restore = filesUi.consumeRestoreFocus()
        val target = restore ?: if (page.entries.isNotEmpty() && focusedPath != page.path) 0 else null
        if (target != null && target in page.entries.indices) {
            focusedPath = page.path
            delay(55)
            runCatching { listState.animateScrollToItem(target) }
            runCatching { rowFocus.getOrNull(target)?.requestFocus() }
        } else if (page.entries.isEmpty() && !page.loading) {
            delay(55)
            runCatching { refreshFocus.requestFocus() }
        }
    }
    when {
        page.loading && page.entries.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = LumaColors.Accent,
                        strokeWidth = 1.5.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("正在读取…", fontSize = 8.sp, color = LumaColors.Tertiary)
                }
            }
        }

        page.error != null && page.entries.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FlowEmptyCard(
                        icon = Icons.Outlined.WarningAmber,
                        title = "无法读取文件夹",
                        subtitle = page.error,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowButton(label = "重试", onClick = onRefresh, height = 22.dp, fontSize = 8.5f)
                }
            }
        }

        page.entries.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                FlowEmptyCard(
                    icon = Icons.Outlined.Folder,
                    title = "此文件夹为空",
                    subtitle = "返回上一级选择其它目录",
                )
            }
        }

        else -> {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(page.entries, key = { _, entry -> entry.fullPath.ifBlank { entry.name } }) { index, entry ->
                    val fullPath = entry.fullPath.ifBlank { FileTransferState.childOf(page.path, entry.name) }
                    val selected = downloadMode && fullPath in selectedIds
                    val disabled = !downloadMode && !entry.isDirectory
                    RemoteRow(
                        entry = entry,
                        selected = selected,
                        disabled = disabled,
                        downloadMode = downloadMode,
                        onClick = {
                            if (entry.isDirectory) {
                                onOpenFolder(entry)
                            } else if (downloadMode) {
                                onTogglePick(entry)
                            }
                        },
                        onToggle = { onTogglePick(entry) },
                        focusRequester = rowFocus.getOrNull(index),
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteRow(
    entry: FileEntry,
    selected: Boolean,
    disabled: Boolean,
    downloadMode: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    focusRequester: FocusRequester?,
) {
    val bg by animateColorAsState(
        if (selected) FlowRowSelected else Color.Transparent,
        tween(LumaMotion.Select),
        label = "remote-row-bg",
    )
    val border by animateColorAsState(
        if (selected) FlowAccentLine else Color.Transparent,
        tween(LumaMotion.Select),
        label = "remote-row-border",
    )
    val selfFocus = focusRequester ?: remember { FocusRequester() }
    val checkFocus = remember { FocusRequester() }
    LumaFocusable(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(36.dp),
        cornerRadius = 5.dp,
        enabled = !disabled,
        focusRequester = selfFocus,
        onNavigateKey = { key ->
            when {
                downloadMode && key == Key.DirectionRight -> {
                    runCatching { checkFocus.requestFocus() }
                    true
                }

                downloadMode && key == Key.ButtonY -> {
                    onToggle()
                    true
                }

                else -> false
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (disabled) 0.42f else 1f }
                .clip(RoundedCornerShape(5.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(5.dp))
                .padding(start = 5.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowIconTile(
                    icon = if (entry.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
                    size = 21.dp,
                    corner = 5.dp,
                    iconSize = 11.dp,
                    accent = entry.isDirectory,
                    tint = if (entry.isDirectory) LumaColors.Accent else LumaColors.Secondary,
                )
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = LumaColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (entry.isDirectory) {
                            if (downloadMode) "文件夹 · 点名称进入，勾选整夹下载" else "文件夹 · 点击进入"
                        } else {
                            fileTypeLabel(entry.name)
                        },
                        fontSize = 7.sp,
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                if (entry.isDirectory) "—" else formatTransferSize(entry.size.coerceAtLeast(0L)),
                fontSize = 8.sp,
                color = LumaColors.Secondary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(ColSize).padding(end = 4.dp),
            )
            Text(
                formatTransferMtime(entry.modifiedTime),
                fontSize = 7.5.sp,
                color = LumaColors.Tertiary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(ColTime).padding(end = 4.dp),
            )
            Row(
                Modifier.width(ColTrail),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (entry.isDirectory) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = LumaColors.Tertiary,
                        modifier = Modifier.size(10.dp),
                    )
                    if (downloadMode) Spacer(Modifier.width(4.dp))
                }
                if (downloadMode) {
                    FlowCheckbox(
                        checked = selected,
                        onToggle = onToggle,
                        focusRequester = checkFocus,
                        onNavigateKey = { key ->
                            when (key) {
                                Key.DirectionLeft -> {
                                    runCatching { selfFocus.requestFocus() }
                                    true
                                }

                                Key.ButtonY -> {
                                    onToggle()
                                    true
                                }

                                else -> false
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun LocalBrowserPage(
    filesUi: FilesUiState,
    localState: LocalFilesUiState,
    uploadMode: Boolean,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onSelectVolume: (LocalVolume) -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onOpenEntry: (LocalEntry) -> Unit,
    onNext: () -> Unit,
) {
    val current = localState.current
    val volume = localState.volumes.firstOrNull { it.id == current?.volumeId }
        ?: localState.volumes.firstOrNull()
    val volumeLabel = volume?.label ?: current?.label ?: "本机存储"
    val picks = filesUi.localPicks
    val pending = filesUi.pendingTransfer?.takeIf { !it.upload }?.items.orEmpty()
    val selectedIds = filesUi.localSelected
    val keys = rememberFlowKeysHint()
    val refreshFocus = remember { FocusRequester() }
    val permissionFocus = remember { FocusRequester() }
    val initialPermissionFocus = remember { mutableStateOf(false) }
    LaunchedEffect(localState.permissionPrompt) {
        if (localState.permissionPrompt && !initialPermissionFocus.value) {
            initialPermissionFocus.value = true
            delay(90)
            runCatching { permissionFocus.requestFocus() }
        }
    }
    val sub = when {
        localState.permissionPrompt -> "需要所有文件访问权限"
        else -> "$volumeLabel · 已授权所有文件访问"
    }
    val navBack: () -> Unit = {
        if (localState.stack.size > 1 && !localState.permissionPrompt) onUp() else onBack()
    }
    Column(Modifier.fillMaxSize().background(LumaColors.Bg)) {
        FlowTopBar(
            title = if (uploadMode) "从本地上传" else "从远程下载",
            sub = sub,
            onBack = navBack,
        ) {
            if (uploadMode) {
                FlowStepPills(
                    firstActive = true,
                    firstDone = false,
                    firstLabel = "选择本机文件",
                    secondLabel = "选择电脑目录",
                    secondActive = false,
                )
            } else {
                FlowStepPills(
                    firstActive = false,
                    firstDone = true,
                    firstLabel = "选择远程文件",
                    secondLabel = "选择保存位置",
                    secondActive = true,
                )
            }
        }
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // Left rail
            Column(
                Modifier
                    .width(111.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(LumaColors.Surface1)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp))
                    .padding(6.dp),
            ) {
                Text(
                    "位置",
                    fontSize = 7.sp,
                    letterSpacing = 0.4.sp,
                    color = LumaColors.Tertiary,
                    modifier = Modifier.padding(start = 4.dp, top = 3.dp, bottom = 1.dp),
                )
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    localState.volumes.forEachIndexed { index, vol ->
                        val icon = when (vol.kind) {
                            LocalVolumeKind.INTERNAL -> Icons.Outlined.Smartphone
                            LocalVolumeKind.SD -> Icons.Outlined.SdCard
                            LocalVolumeKind.USB -> Icons.Outlined.Usb
                            LocalVolumeKind.OTHER -> Icons.Outlined.Storage
                        }
                        RemoteRailItem(
                            label = vol.label,
                            detail = vol.path,
                            active = current != null && vol.id == current.volumeId,
                            icon = icon,
                            onClick = { onSelectVolume(vol) },
                            focusRequester = null,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(LumaColors.Surface2)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(5.dp))
                        .padding(6.dp),
                ) {
                    val count = if (uploadMode) picks.size else pending.size
                    val size = (if (uploadMode) picks else pending).sumOf { it.size.coerceAtLeast(0L) }
                    Text(
                        if (uploadMode) "已选项目" else "待下载",
                        fontSize = 7.sp,
                        letterSpacing = 0.3.sp,
                        color = LumaColors.Tertiary,
                    )
                    Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            "$count",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LumaColors.Accent,
                        )
                        Text(
                            " 项" + if (count > 0) " · ${formatTransferSize(size)}" else "",
                            fontSize = 8.5.sp,
                            color = LumaColors.Text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            // Middle
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                FlowPathBar(
                    path = current?.path ?: if (localState.permissionPrompt) "等待授权" else "",
                    parentEnabled = localState.stack.size > 1,
                    loading = localState.loading,
                    onUp = onUp,
                    onRefresh = onRefresh,
                    refreshFocus = refreshFocus,
                )
                if (!uploadMode && !localState.permissionPrompt) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(FlowAccentSoft)
                            .border(1.dp, FlowAccentLine, RoundedCornerShape(5.dp))
                            .padding(horizontal = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Download,
                            contentDescription = null,
                            tint = LumaColors.Accent,
                            modifier = Modifier.size(10.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "当前文件夹将保存 ${pending.size} 项 · 点击文件夹可继续进入",
                            fontSize = 8.sp,
                            color = LumaColors.Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(LumaColors.Surface1)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp)),
                ) {
                    if (localState.permissionPrompt) {
                        Column(
                            Modifier.fillMaxSize().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            FlowEmptyCard(
                                icon = Icons.Outlined.FolderOpen,
                                title = "需要所有文件访问权限",
                                subtitle = localState.error
                                    ?: "浏览本机存储、SD 卡和 U 盘需要“所有文件访问权限”。",
                            )
                            Spacer(Modifier.height(8.dp))
                            LumaFocusable(
                                onClick = onRequestPermission,
                                modifier = Modifier.height(25.dp),
                                cornerRadius = 5.5.dp,
                                focusRequester = permissionFocus,
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(5.5.dp))
                                        .background(LumaColors.Accent)
                                        .border(1.dp, LumaColors.Accent, RoundedCornerShape(5.5.dp))
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "授予权限",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LumaColors.OnAccent,
                                    )
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            ListHeader()
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                AnimatedContent(
                                    targetState = FlowLocalListPage(
                                        path = current?.path ?: "",
                                        entries = localState.entries,
                                        loading = localState.loading || current == null,
                                        error = localState.error,
                                    ),
                                    contentKey = { it.path },
                                    modifier = Modifier.fillMaxSize(),
                                    transitionSpec = {
                                        val forward = pathDepth(targetState.path) >= pathDepth(initialState.path)
                                        val dir = if (forward) 1 else -1
                                        (
                                            fadeIn(tween(150)) +
                                                slideInHorizontally(tween(LumaMotion.PageIn)) { full ->
                                                    if (dir > 0) full / 8 else -full / 8
                                                }
                                            ).togetherWith(
                                            fadeOut(tween(LumaMotion.PageOut)) +
                                                slideOutHorizontally(tween(110)) { full ->
                                                    if (dir > 0) -full / 14 else full / 14
                                                },
                                        ).using(SizeTransform(clip = false))
                                    },
                                    label = "local-list-page",
                                ) { page ->
                                    LocalListContent(
                                        page = page,
                                        localState = localState,
                                        uploadMode = uploadMode,
                                        selectedIds = selectedIds,
                                        onOpenEntry = onOpenEntry,
                                        onTogglePick = { filesUi.toggleLocalPick(it) },
                                        onRefresh = onRefresh,
                                        refreshFocus = refreshFocus,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // Right detail
            Column(
                Modifier
                    .width(161.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(LumaColors.Surface1)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (uploadMode) {
                    val hasFile = picks.any { !it.isDirectory }
                    val totalSize = picks.sumOf { it.size.coerceAtLeast(0L) }
                    Column {
                        Text("已选项目", fontSize = 7.sp, letterSpacing = 0.4.sp, color = LumaColors.Tertiary)
                        Text(
                            "${picks.size} 项",
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LumaColors.Text,
                        )
                        Text(
                            (if (hasFile && picks.isNotEmpty()) "共 ${formatTransferSize(totalSize)} · " else "") +
                                "下一步选择电脑目录",
                            fontSize = 8.sp,
                            color = LumaColors.Secondary,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (picks.isEmpty()) {
                            EmptySelBox(
                                icon = Icons.Outlined.Check,
                                text = "勾选文件或文件夹加入上传列表\n可多选，跨文件夹保留",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(end = 1.dp),
                            ) {
                                itemsIndexed(picks, key = { _, pick -> pick.path }) { _, pick ->
                                    PickRow(
                                        name = pick.name,
                                        isDirectory = pick.isDirectory,
                                        size = pick.size,
                                        onRemove = { filesUi.removeLocalPick(pick.path) },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val localPath = current?.path.orEmpty()
                    val localPathText = localPath.ifBlank {
                        if (localState.permissionPrompt) "尚未授权存储访问" else ""
                    }
                    Column {
                        Text("保存位置", fontSize = 7.sp, letterSpacing = 0.4.sp, color = LumaColors.Tertiary)
                        Text(
                            if (localPath.isNotBlank() && localPath == volume?.path) {
                                volumeLabel
                            } else {
                                flowLeafName(localPath).ifBlank { volumeLabel }
                            },
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LumaColors.Text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                        Text(
                            "$volumeLabel · ${pending.size} 项待下载",
                            fontSize = 8.sp,
                            color = LumaColors.Secondary,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(LumaColors.Surface2)
                            .border(1.dp, LumaColors.Outline, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    ) {
                        Text(
                            localPathText,
                            fontSize = 8.sp,
                            lineHeight = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = LumaColors.Text,
                        )
                    }
                    Text(
                        "将从远程下载 · ${formatTransferSize(pending.sumOf { it.size.coerceAtLeast(0L) })}",
                        fontSize = 7.sp,
                        color = LumaColors.Tertiary,
                    )
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (pending.isEmpty()) {
                            EmptySelBox(
                                icon = Icons.Outlined.Download,
                                text = "没有待下载文件\n返回上一步重新选择",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(end = 1.dp),
                            ) {
                                itemsIndexed(pending, key = { _, pick -> pick.path }) { _, pick ->
                                    PickRow(
                                        name = pick.name,
                                        isDirectory = pick.isDirectory,
                                        size = pick.size,
                                        onRemove = null,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(39.dp)
                .background(LumaColors.Surface1)
                .border(0.5.dp, LumaColors.Outline)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowButton(
                label = if (uploadMode) "取消" else "上一步：重新选择文件",
                onClick = onBack,
                ghost = true,
                height = 25.dp,
                fontSize = 9.5f,
                cornerRadius = 5.5.dp,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                keys,
                fontSize = 7.5.sp,
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(7.dp))
            val count = if (uploadMode) picks.size else pending.size
            FlowButton(
                label = if (uploadMode) {
                    "下一步：选择电脑目录" + if (count > 0) " ($count)" else ""
                } else {
                    "下载到此处" + if (count > 0) " ($count)" else ""
                },
                onClick = onNext,
                primary = true,
                enabled = count > 0 && !localState.permissionPrompt,
                height = 25.dp,
                fontSize = 9.5f,
                cornerRadius = 5.5.dp,
            )
        }
    }
}

private data class FlowLocalListPage(
    val path: String,
    val entries: List<LocalEntry>,
    val loading: Boolean,
    val error: String?,
)

@Composable
private fun LocalListContent(
    page: FlowLocalListPage,
    localState: LocalFilesUiState,
    uploadMode: Boolean,
    selectedIds: Map<String, TransferPick>,
    onOpenEntry: (LocalEntry) -> Unit,
    onTogglePick: (LocalEntry) -> Unit,
    onRefresh: () -> Unit,
    refreshFocus: FocusRequester,
) {
    val listState = rememberLazyListState()
    val rowFocus = remember(page.path, page.entries.size) {
        List(page.entries.size) { FocusRequester() }
    }
    var focusedPath by remember(page.path) { mutableStateOf<String?>(null) }
    LaunchedEffect(page.path, page.entries, page.loading) {
        if (page.loading) return@LaunchedEffect
        val restore = localState.consumeRestoreFocus()
        val target = restore ?: if (page.entries.isNotEmpty() && focusedPath != page.path) 0 else null
        if (target != null && target in page.entries.indices) {
            focusedPath = page.path
            delay(55)
            runCatching { listState.animateScrollToItem(target) }
            runCatching { rowFocus.getOrNull(target)?.requestFocus() }
        } else if (page.entries.isEmpty() && !page.loading) {
            delay(55)
            runCatching { refreshFocus.requestFocus() }
        }
    }
    when {
        page.loading && page.entries.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = LumaColors.Accent,
                        strokeWidth = 1.5.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("正在读取…", fontSize = 8.sp, color = LumaColors.Tertiary)
                }
            }
        }

        page.error != null && page.entries.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FlowEmptyCard(
                        icon = Icons.Outlined.WarningAmber,
                        title = "无法读取文件夹",
                        subtitle = page.error,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowButton(label = "重试", onClick = onRefresh, height = 22.dp, fontSize = 8.5f)
                }
            }
        }

        page.entries.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                FlowEmptyCard(
                    icon = Icons.Outlined.Folder,
                    title = "此文件夹为空",
                    subtitle = "返回上一级选择其它目录",
                )
            }
        }

        else -> {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(page.entries, key = { _, entry -> entry.path }) { index, entry ->
                    val selected = uploadMode && entry.path in selectedIds
                    val disabled = !uploadMode && !entry.isDirectory
                    LocalRow(
                        entry = entry,
                        selected = selected,
                        disabled = disabled,
                        uploadMode = uploadMode,
                        onClick = {
                            if (entry.isDirectory) {
                                onOpenEntry(entry)
                            } else if (uploadMode) {
                                onTogglePick(entry)
                            }
                        },
                        onToggle = { onTogglePick(entry) },
                        focusRequester = rowFocus.getOrNull(index),
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalRow(
    entry: LocalEntry,
    selected: Boolean,
    disabled: Boolean,
    uploadMode: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    focusRequester: FocusRequester?,
) {
    val bg by animateColorAsState(
        if (selected) FlowRowSelected else Color.Transparent,
        tween(LumaMotion.Select),
        label = "local-row-bg",
    )
    val border by animateColorAsState(
        if (selected) FlowAccentLine else Color.Transparent,
        tween(LumaMotion.Select),
        label = "local-row-border",
    )
    val selfFocus = focusRequester ?: remember { FocusRequester() }
    val checkFocus = remember { FocusRequester() }
    LumaFocusable(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(36.dp),
        cornerRadius = 5.dp,
        enabled = !disabled,
        focusRequester = selfFocus,
        onNavigateKey = { key ->
            when {
                uploadMode && key == Key.DirectionRight -> {
                    runCatching { checkFocus.requestFocus() }
                    true
                }

                uploadMode && key == Key.ButtonY -> {
                    onToggle()
                    true
                }

                else -> false
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (disabled) 0.42f else 1f }
                .clip(RoundedCornerShape(5.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(5.dp))
                .padding(start = 5.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowIconTile(
                    icon = if (entry.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
                    size = 21.dp,
                    corner = 5.dp,
                    iconSize = 11.dp,
                    accent = entry.isDirectory,
                    tint = if (entry.isDirectory) LumaColors.Accent else LumaColors.Secondary,
                )
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = LumaColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (entry.isDirectory) {
                            if (uploadMode) "文件夹 · 点名称进入，勾选整夹上传" else "文件夹 · 点击进入"
                        } else {
                            fileTypeLabel(entry.name)
                        },
                        fontSize = 7.sp,
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                if (entry.isDirectory) "—" else formatTransferSize(entry.size.coerceAtLeast(0L)),
                fontSize = 8.sp,
                color = LumaColors.Secondary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(ColSize).padding(end = 4.dp),
            )
            Text(
                formatTransferMtime(entry.modifiedTime),
                fontSize = 7.5.sp,
                color = LumaColors.Tertiary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(ColTime).padding(end = 4.dp),
            )
            Row(
                Modifier.width(ColTrail),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (entry.isDirectory) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = LumaColors.Tertiary,
                        modifier = Modifier.size(10.dp),
                    )
                    if (uploadMode) Spacer(Modifier.width(4.dp))
                }
                if (uploadMode) {
                    FlowCheckbox(
                        checked = selected,
                        onToggle = onToggle,
                        focusRequester = checkFocus,
                        onNavigateKey = { key ->
                            when (key) {
                                Key.DirectionLeft -> {
                                    runCatching { selfFocus.requestFocus() }
                                    true
                                }

                                Key.ButtonY -> {
                                    onToggle()
                                    true
                                }

                                else -> false
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ListHeader() {
    Row(
        Modifier
            .fillMaxWidth()
            .height(21.dp)
            .border(0.5.dp, LumaColors.Outline)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "名称",
            fontSize = 7.sp,
            letterSpacing = 0.28.sp,
            color = LumaColors.Tertiary,
            modifier = Modifier.weight(1f),
        )
        Text(
            "大小",
            fontSize = 7.sp,
            letterSpacing = 0.28.sp,
            color = LumaColors.Tertiary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(ColSize).padding(end = 4.dp),
        )
        Text(
            "修改时间",
            fontSize = 7.sp,
            letterSpacing = 0.28.sp,
            color = LumaColors.Tertiary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(ColTime).padding(end = 4.dp),
        )
        Spacer(Modifier.width(ColTrail))
    }
}

@Composable
private fun RemoteRailItem(
    label: String,
    detail: String,
    active: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    val bg by animateColorAsState(
        if (active) LumaColors.Surface3 else Color.Transparent,
        tween(LumaMotion.Select),
        label = "rail-item-bg",
    )
    val border by animateColorAsState(
        if (active) LumaColors.Outline else Color.Transparent,
        tween(LumaMotion.Select),
        label = "rail-item-border",
    )
    LumaFocusable(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(29.dp),
        cornerRadius = 4.5.dp,
        focusRequester = focusRequester,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(4.5.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(4.5.dp))
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (active) LumaColors.Accent else LumaColors.Tertiary,
                modifier = Modifier.size(11.dp),
            )
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    fontSize = 8.5.sp,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    color = if (active) LumaColors.Text else LumaColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    detail,
                    fontSize = 6.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = LumaColors.Tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun FlowPathBar(
    path: String,
    parentEnabled: Boolean,
    loading: Boolean,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    refreshFocus: FocusRequester? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(27.dp)
            .clip(RoundedCornerShape(5.5.dp))
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(5.5.dp))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Up button
        LumaFocusable(
            onClick = onUp,
            modifier = Modifier.size(19.dp),
            cornerRadius = 4.dp,
            enabled = parentEnabled,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.ArrowUpward,
                    contentDescription = "上一级",
                    tint = if (parentEnabled) LumaColors.Secondary else LumaColors.Tertiary.copy(alpha = 0.35f),
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Row(
            Modifier.weight(1f).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Folder,
                contentDescription = null,
                tint = LumaColors.Accent,
                modifier = Modifier.size(10.dp),
            )
            Spacer(Modifier.width(4.5.dp))
            Text(
                path,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                color = LumaColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        LumaFocusable(
            onClick = onRefresh,
            modifier = Modifier.size(19.dp),
            cornerRadius = 4.dp,
            focusRequester = refreshFocus,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val rotation by animateFloatAsState(
                    targetValue = if (loading) 360f else 0f,
                    animationSpec = tween(if (loading) 700 else 0),
                    label = "refresh-rotation",
                )
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = "刷新",
                    tint = LumaColors.Secondary,
                    modifier = Modifier
                        .size(11.dp)
                        .graphicsLayer { rotationZ = rotation },
                )
            }
        }
    }
}

@Composable
private fun FlowCheckbox(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onNavigateKey: ((Key) -> Boolean)? = null,
) {
    val bg by animateColorAsState(
        if (checked) LumaColors.Accent else LumaColors.Surface2,
        tween(LumaMotion.Select),
        label = "check-bg",
    )
    val border by animateColorAsState(
        if (checked) LumaColors.Accent else LumaColors.OutlineStrong,
        tween(LumaMotion.Select),
        label = "check-border",
    )
    val checkScale by animateFloatAsState(
        if (checked) 1f else 0f,
        tween(LumaMotion.Select),
        label = "check-scale",
    )
    LumaFocusable(
        onClick = onToggle,
        modifier = modifier.size(22.dp),
        cornerRadius = 4.dp,
        focusRequester = focusRequester,
        onNavigateKey = onNavigateKey,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(15.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = LumaColors.OnAccent,
                    modifier = Modifier
                        .size(9.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                            alpha = checkScale
                        },
                )
            }
        }
    }
}

@Composable
private fun SelRow(
    name: String,
    isDirectory: Boolean,
    size: Long,
    onRemove: (() -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.5.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(4.5.dp))
            .padding(horizontal = 5.dp, vertical = 4.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
            contentDescription = null,
            tint = LumaColors.Secondary,
            modifier = Modifier.size(10.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            name,
            fontSize = 8.sp,
            color = LumaColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            if (isDirectory) "文件夹" else formatTransferSize(size),
            fontSize = 6.5.sp,
            color = LumaColors.Tertiary,
            maxLines = 1,
        )
        if (onRemove != null) {
            Spacer(Modifier.width(2.dp))
            LumaFocusable(
                onClick = onRemove,
                modifier = Modifier.size(16.dp),
                cornerRadius = 3.5.dp,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "移除",
                        tint = LumaColors.Tertiary,
                        modifier = Modifier.size(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PickRow(
    name: String,
    isDirectory: Boolean,
    size: Long,
    onRemove: (() -> Unit)?,
) {
    SelRow(name = name, isDirectory = isDirectory, size = size, onRemove = onRemove)
}

@Composable
private fun EmptySelBox(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(5.dp))
            .dashedBorder(LumaColors.Outline, 5.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = LumaColors.Tertiary, modifier = Modifier.size(17.dp))
        Text(text, fontSize = 8.sp, lineHeight = 11.sp, color = LumaColors.Tertiary, textAlign = TextAlign.Center)
    }
}
