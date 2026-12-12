package com.sour.duoremote.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.R
import com.sour.duoremote.protocol.file.FileEntry
import com.sour.duoremote.session.ActiveTransfer
import com.sour.duoremote.session.FileTransferState
import com.sour.duoremote.session.TransferKind
import com.sour.duoremote.session.TransferStatus
import com.sour.duoremote.ui.components.BannerTone
import com.sour.duoremote.ui.components.DuoAction
import com.sour.duoremote.ui.components.DuoActionBar
import com.sour.duoremote.ui.components.DuoBanner
import com.sour.duoremote.ui.components.DuoPageHeader
import com.sour.duoremote.ui.components.DuoTabBar
import com.sour.duoremote.ui.components.gamepadFocusRing
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bottom-panel remote file browser. Local selection is handled by [LocalPickerScreen] so the
 * transfer path never starts the system DocumentsUI; this screen only raises upload/download
 * intents to MainActivity.
 */
@Composable
fun FilesScreen(
    state: FileTransferState,
    ui: FilesUiState,
    onList: (String) -> Unit,
    onConfirmPath: () -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    onUpload: () -> Unit,
    onDownload: (List<FileEntry>) -> Unit,
    onDownloadFolder: (FileEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val entries = state.entries
    val selectedIndex = ui.index.coerceIn(0, maxOf(0, entries.size - 1))
    val selected = entries.getOrNull(selectedIndex)
    val markedCount = ui.marked.size
    val parent = state.parentPath()
    val keyboard = LocalSoftwareKeyboardController.current
    val pathFocus = remember { FocusRequester() }

    LaunchedEffect(ui.pathEditorOpen) {
        if (ui.pathEditorOpen) {
            delay(120)
            runCatching { pathFocus.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    fun open(path: String) {
        ui.error = null
        ui.select(0)
        onList(path)
    }

    val back: () -> Unit = {
        when {
            ui.tab == FilesTab.QUEUE -> ui.tab = FilesTab.BROWSE
            parent != null -> open(parent)
            else -> onClose()
        }
    }
    BackHandler(onBack = back)

    LaunchedEffect(entries.size) { ui.clamp(entries.size) }

    BoxWithConstraints(modifier.fillMaxSize().background(colors.bg)) {
        val wide = maxWidth >= 700.dp
        Column(Modifier.fillMaxSize()) {
            DuoPageHeader(
                title = "文件传输",
                subtitle = state.path,
                onBack = back,
                trailing = transferSummary(state.transfer),
                compact = !wide,
            )
            DuoTabBar(
                items = FilesTab.entries.map { it.label },
                selectedIndex = ui.tab.ordinal,
                onSelect = { ui.tab = FilesTab.entries[it] },
                compact = !wide,
                focusIndex = ui.tab.ordinal,
            )
            val message = ui.error ?: state.error ?: ui.notice ?: state.notice
            if (message != null) {
                DuoBanner(
                    text = message,
                    tone = if (ui.error != null || state.error != null) BannerTone.Error else BannerTone.Info,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
            }
            LumaTabTransition(
                index = ui.tab.ordinal,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { index ->
                val tab = FilesTab.entries[index.coerceIn(0, FilesTab.entries.lastIndex)]
                Column(Modifier.fillMaxSize()) {
                    when (tab) {
                        FilesTab.BROWSE -> {
                            // The outgoing tab stays composed briefly; give each instance its
                            // own scroll state so two lazy lists never share one.
                            val listState = rememberLazyListState()
                            LaunchedEffect(ui.index, entries.size) {
                                if (entries.isNotEmpty()) {
                                    runCatching {
                                        listState.animateScrollToItem(
                                            ui.index.coerceIn(0, entries.lastIndex),
                                        )
                                    }
                                }
                            }
                            DuoActionBar(
                                actions = listOf(
                                    DuoAction("上级", enabled = parent != null),
                                    DuoAction("刷新"),
                                    DuoAction("路径"),
                                    DuoAction("上传", primary = true),
                                    DuoAction(
                                        when {
                                            markedCount > 0 -> "下载已选 $markedCount 个"
                                            selected?.isDirectory == true -> "下载此文件夹"
                                            else -> "下载"
                                        },
                                        enabled = markedCount > 0 || selected != null,
                                    ),
                                ),
                                onAction = { actionIndex ->
                                    ui.error = null
                                    when (actionIndex) {
                                        0 -> parent?.let(::open)
                                        1 -> onList(state.path)
                                        2 -> ui.openPathEditor(state.path)
                                        3 -> onUpload()
                                        4 -> when {
                                            markedCount > 0 -> onDownload(ui.markedEntries)
                                            selected == null -> ui.error = "请选择一个文件"
                                            selected.isDirectory -> onDownloadFolder(selected)
                                            else -> onDownload(listOf(selected))
                                        }
                                    }
                                },
                                height = 44,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                            )
                            FileList(
                                state = state,
                                entries = entries,
                                selectedIndex = selectedIndex,
                                listState = listState,
                                isMarked = ui::isMarked,
                                onSelect = ui::select,
                                onOpen = ::open,
                                onToggleMark = ui::toggleMarked,
                                onDownloadFolder = onDownloadFolder,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        FilesTab.QUEUE -> TransferQueue(
                            state = state,
                            onCancel = onCancel,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            FooterHint(ui.tab)
        }
        if (ui.pathEditorOpen) {
            PathEditorOverlay(
                ui = ui,
                focusRequester = pathFocus,
                onConfirm = onConfirmPath,
            )
        }
    }
}

@Composable
private fun PathEditorOverlay(
    ui: FilesUiState,
    focusRequester: FocusRequester,
    onConfirm: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .imePadding()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = {}),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .padding(top = 8.dp)
                .width(560.dp)
                .heightIn(max = 260.dp)
                .clip(LumaShapes.sheet)
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, LumaShapes.sheet)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "跳转目录",
                style = LumaType.titleM,
                color = LumaColors.Text,
            )
            Text(
                "输入远端绝对路径，或相对当前目录的路径",
                style = LumaType.caption,
                color = LumaColors.Tertiary,
            )
            OutlinedTextField(
                value = ui.pathDraft,
                onValueChange = { ui.pathDraft = it },
                singleLine = true,
                label = { Text("远端路径") },
                textStyle = LumaType.bodyL,
                shape = RoundedCornerShape(10.dp),
                colors = pathFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onConfirm() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
            if (ui.error != null) {
                DuoBanner(text = ui.error.orEmpty(), tone = BannerTone.Error)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PathOverlayButton(
                    label = "取消",
                    primary = false,
                    enabled = true,
                    onClick = ui::closePathEditor,
                )
                PathOverlayButton(
                    label = "跳转",
                    primary = true,
                    enabled = ui.pathDraft.text.isNotBlank(),
                    onClick = onConfirm,
                )
            }
        }
    }
}

@Composable
private fun pathFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LumaColors.Text,
    unfocusedTextColor = LumaColors.Text,
    focusedContainerColor = LumaColors.Surface1,
    unfocusedContainerColor = LumaColors.Surface1,
    cursorColor = LumaColors.Accent,
    focusedBorderColor = LumaColors.Accent,
    unfocusedBorderColor = LumaColors.Outline,
    focusedLabelColor = LumaColors.Accent,
    unfocusedLabelColor = LumaColors.Tertiary,
)

@Composable
private fun PathOverlayButton(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(
                when {
                    !enabled -> LumaColors.Surface1
                    primary -> LumaColors.Accent
                    else -> LumaColors.Surface1
                },
            )
            .border(
                1.dp,
                if (enabled && primary) LumaColors.Accent else LumaColors.Outline,
                RoundedCornerShape(9.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = LumaType.bodyM.copy(fontWeight = FontWeight.SemiBold),
            color = when {
                !enabled -> LumaColors.Tertiary
                primary -> LumaColors.OnAccent
                else -> LumaColors.Text
            },
        )
    }
}

@Composable
private fun FileList(
    state: FileTransferState,
    entries: List<FileEntry>,
    selectedIndex: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    isMarked: (FileEntry) -> Boolean,
    onSelect: (Int) -> Unit,
    onOpen: (String) -> Unit,
    onToggleMark: (FileEntry) -> Unit,
    onDownloadFolder: (FileEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    when {
        state.loading && entries.isEmpty() -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = colors.accent,
                strokeWidth = 2.dp,
            )
        }

        entries.isEmpty() -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (state.loading) "正在读取…" else "此文件夹为空",
                style = LumaType.bodyM,
                color = LumaColors.Tertiary,
            )
        }

        else -> LazyColumn(
            state = listState,
            modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(
                items = entries,
                key = { index, entry -> "${entry.fullPath}:${entry.name}:$index" },
            ) { index, entry ->
                val selected = index == selectedIndex
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .gamepadFocusRing(selected, 10.dp)
                        .clip(LumaShapes.card)
                        .background(
                            if (selected) {
                                Brush.horizontalGradient(
                                    listOf(LumaColors.Accent.copy(alpha = 0.13f), LumaColors.Surface1),
                                )
                            } else {
                                Brush.horizontalGradient(
                                    listOf(LumaColors.Surface1, LumaColors.Surface1),
                                )
                            },
                        )
                        .border(
                            1.dp,
                            if (selected) LumaColors.Accent.copy(alpha = 0.38f)
                            else LumaColors.Outline.copy(alpha = 0.55f),
                            LumaShapes.card,
                        )
                        .clickable {
                            onSelect(index)
                            if (entry.isDirectory) {
                                onOpen(
                                    entry.fullPath.ifBlank {
                                        FileTransferState.childOf(state.path, entry.name)
                                    },
                                )
                            }
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (entry.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
                        contentDescription = null,
                        tint = if (entry.isDirectory) LumaColors.Accent else LumaColors.Secondary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            entry.name,
                            style = LumaType.bodyL.copy(
                                fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = LumaColors.Text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (entry.isDirectory) "文件夹" else formatSize(entry.size),
                            style = LumaType.caption,
                            color = LumaColors.Tertiary,
                            maxLines = 1,
                        )
                    }
                    Text(
                        formatTime(entry.modifiedTime),
                        style = LumaType.caption,
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                    )
                    if (entry.isDirectory) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .size(30.dp)
                                .clickable {
                                    onSelect(index)
                                    onDownloadFolder(entry)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Download,
                                contentDescription = "下载此文件夹",
                                tint = LumaColors.Tertiary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.width(6.dp))
                        val marked = isMarked(entry)
                        Box(
                            Modifier
                                .size(30.dp)
                                .clickable { onToggleMark(entry) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (marked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                contentDescription = if (marked) "取消选择" else "加入下载列表",
                                tint = if (marked) LumaColors.Accent else LumaColors.Tertiary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferQueue(
    state: FileTransferState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val transfer = state.transfer
    if (transfer == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Outlined.Download,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "暂无传输任务",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = colors.textTertiary,
                )
            }
        }
        return
    }

    Column(modifier.fillMaxSize().padding(12.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(LumaShapes.card)
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, LumaShapes.card)
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (transfer.kind == TransferKind.UPLOAD) Icons.Outlined.Upload else Icons.Outlined.Download,
                    contentDescription = null,
                    tint = LumaColors.Accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        transfer.name,
                        style = LumaType.bodyL.copy(fontWeight = FontWeight.SemiBold),
                        color = LumaColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        statusLabel(transfer),
                        style = LumaType.caption,
                        color = when (transfer.status) {
                            TransferStatus.FAILED -> LumaColors.Error
                            TransferStatus.COMPLETED -> LumaColors.Success
                            else -> LumaColors.Tertiary
                        },
                        maxLines = 1,
                    )
                }
                Text(
                    "${(transfer.progress * 100).toInt()}%",
                    style = LumaType.bodyL.copy(fontWeight = FontWeight.Medium),
                    color = LumaColors.Accent,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { transfer.progress },
                modifier = Modifier.fillMaxWidth().height(5.dp),
                color = LumaColors.Accent,
                trackColor = LumaColors.Outline,
            )
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${formatSize(transfer.done)} / ${formatSize(transfer.total)}",
                    style = LumaType.caption,
                    color = LumaColors.Tertiary,
                )
                Spacer(Modifier.weight(1f))
                if (transfer.status in ACTIVE_STATUSES) {
                    TextButton(onClick = onCancel) {
                        Text("取消", style = LumaType.bodyM, color = LumaColors.Error)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "同一时间只支持一个传输任务；断开连接会中止当前任务。",
            style = LumaType.caption,
            color = LumaColors.Tertiary,
        )
    }
}

@Composable
fun FilesTopPreview(
    state: FileTransferState,
    modifier: Modifier = Modifier,
) {
    val transfer = state.transfer
    Box(
        modifier
            .fillMaxSize()
            .background(LumaColors.StageBg),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(LumaColors.Accent.copy(alpha = 0.13f), androidx.compose.ui.graphics.Color.Transparent),
                    center = Offset(size.width * 0.83f, size.height * 0.5f),
                    radius = size.minDimension * 0.55f,
                ),
                radius = size.minDimension * 0.55f,
                center = Offset(size.width * 0.83f, size.height * 0.5f),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 30.dp, vertical = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_brand_icon),
                    contentDescription = "DuoRemote",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "DuoRemote",
                    style = LumaType.label.copy(fontWeight = FontWeight.Bold),
                    color = LumaColors.Text,
                )
                Spacer(Modifier.width(8.dp))
                Text("· 文件", style = LumaType.micro, color = LumaColors.Tertiary)
                Spacer(Modifier.weight(1f))
                Text(
                    "READ ONLY",
                    style = LumaType.micro.copy(letterSpacing = 3.sp, fontWeight = FontWeight.SemiBold),
                    color = LumaColors.Tertiary,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "文件传输",
                style = LumaType.caption.copy(letterSpacing = 2.sp),
                color = LumaColors.Accent,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "远程文件",
                fontSize = 34.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.SemiBold,
                color = LumaColors.Text,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "上屏只读 · 操作全部在下屏",
                style = LumaType.bodyL,
                color = LumaColors.Secondary,
            )
            Spacer(Modifier.height(20.dp))
            Column(
                Modifier
                    .fillMaxWidth(0.72f)
                    .clip(LumaShapes.card)
                    .background(LumaColors.Surface1)
                    .border(1.dp, LumaColors.Outline, LumaShapes.card)
                    .padding(16.dp),
            ) {
                Text(
                    "当前目录",
                    style = LumaType.micro,
                    color = LumaColors.Tertiary,
                )
                Text(
                    state.path,
                    style = LumaType.titleM.copy(fontWeight = FontWeight.SemiBold),
                    color = LumaColors.Text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${state.entries.size} 个项目" + if (state.loading) " · 正在读取" else "",
                    style = LumaType.caption,
                    color = LumaColors.Tertiary,
                )
            }
            if (transfer != null) {
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier
                        .fillMaxWidth(0.72f)
                        .clip(LumaShapes.card)
                        .background(LumaColors.Surface1)
                        .border(1.dp, LumaColors.Outline, LumaShapes.card)
                        .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (transfer.kind == TransferKind.UPLOAD) Icons.Outlined.Upload else Icons.Outlined.Download,
                            contentDescription = null,
                            tint = LumaColors.Accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                transfer.name,
                                style = LumaType.bodyL.copy(fontWeight = FontWeight.SemiBold),
                                color = LumaColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                statusLabel(transfer),
                                style = LumaType.caption,
                                color = LumaColors.Tertiary,
                            )
                        }
                        Text(
                            "${(transfer.progress * 100).toInt()}%",
                            style = LumaType.bodyL.copy(fontWeight = FontWeight.SemiBold),
                            color = LumaColors.Accent,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { transfer.progress },
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = LumaColors.Accent,
                        trackColor = LumaColors.Outline,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${formatSize(transfer.done)} / ${formatSize(transfer.total)}",
                        style = LumaType.caption,
                        color = LumaColors.Tertiary,
                    )
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Text(
                    "在下屏浏览远端目录，选择文件上传或下载。",
                    style = LumaType.bodyM,
                    color = LumaColors.Secondary,
                )
            }
            val message = state.error ?: state.notice
            if (message != null) {
                Spacer(Modifier.height(10.dp))
                DuoBanner(
                    text = message,
                    tone = if (state.error != null) BannerTone.Error else BannerTone.Info,
                    modifier = Modifier.fillMaxWidth(0.6f),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "上屏只读 · 下屏操作",
                style = LumaType.caption,
                color = LumaColors.Tertiary,
            )
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 48.dp)
                .size(190.dp)
                .clip(CircleShape)
                .background(LumaColors.Accent.copy(alpha = 0.06f))
                .border(1.dp, LumaColors.Accent.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Folder,
                contentDescription = null,
                tint = LumaColors.Accent,
                modifier = Modifier.size(76.dp),
            )
        }
    }
}

@Composable
private fun FooterHint(tab: FilesTab) {
    val colors = LocalDuoColors.current
    val keys = LocalDuoKeys.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (tab == FilesTab.BROWSE) {
                "${keys.confirm} 打开 · ${keys.back} 返回 · ${keys.secondary} 上传 · ${keys.action} 下载 · R2 路径 · L2 多选 · L1/R1 切换"
            } else {
                "${keys.secondary} 取消 · L1/R1 切换 · ${keys.back} 返回"
            },
            style = LumaType.micro,
            color = LumaColors.Tertiary,
            maxLines = 1,
        )
    }
}

private fun statusLabel(transfer: ActiveTransfer): String {
    val base = when (transfer.status) {
        TransferStatus.PREPARING -> "准备中"
        TransferStatus.TRANSFERRING -> "传输中"
        TransferStatus.WAITING -> "等待远端确认"
        TransferStatus.COMPLETED -> "已完成"
        TransferStatus.FAILED -> transfer.message ?: "失败"
        TransferStatus.CANCELED -> "已取消"
    }
    return if (transfer.batchTotal > 1) {
        "第 ${transfer.batchIndex}/${transfer.batchTotal} 个 · $base"
    } else {
        base
    }
}

private fun transferSummary(transfer: ActiveTransfer?): String? {
    if (transfer == null) return null
    return when (transfer.status) {
        TransferStatus.PREPARING -> "准备中"
        TransferStatus.TRANSFERRING -> "${(transfer.progress * 100).toInt()}%"
        TransferStatus.WAITING -> "等待确认"
        TransferStatus.COMPLETED -> "已完成"
        TransferStatus.FAILED -> "传输失败"
        TransferStatus.CANCELED -> "已取消"
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    if (kb < 1.0) return "$bytes B"
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.1f GB", mb / 1024.0)
}

private fun formatTime(seconds: Long): String {
    if (seconds <= 0L) return "—"
    return runCatching {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(seconds * 1000))
    }.getOrDefault("—")
}

private val ACTIVE_STATUSES = setOf(
    TransferStatus.PREPARING,
    TransferStatus.TRANSFERRING,
    TransferStatus.WAITING,
)
