package com.sour.duoremote.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.ui.components.BannerTone
import com.sour.duoremote.ui.components.DuoBanner
import com.sour.duoremote.ui.components.focusRingAmount
import com.sour.duoremote.ui.components.gamepadFocusRing
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.lumaPageEnter
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App-built local file picker, laid out like [FilesScreen]: fixed locations on the left, the
 * listing in the middle and the selected entry / primary action on the right. The system picker
 * is only used for the one-time folder grant.
 */
@Composable
fun LocalPickerScreen(
    state: LocalFilesUiState,
    onBack: () -> Unit,
    onSelectRoot: (LocalRootKind) -> Unit,
    onGrantFolder: () -> Unit,
    onRevokeFolder: () -> Unit,
    onOpen: (LocalEntry) -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onSelect: (Int) -> Unit,
    onToggleMark: (LocalEntry) -> Unit,
    onUploadFolder: (LocalEntry) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keys = LocalDuoKeys.current
    val roots = localRootsForMode(state.mode)
    val listState = rememberLazyListState()
    val currentPath = state.stack.joinToString(" / ") { it.label }
    val selectedIndex = state.index.coerceIn(0, maxOf(0, state.entries.size - 1))
    val selected = state.entries.getOrNull(selectedIndex)
    val markedCount = state.marked.size
    val markedSize = state.markedEntries.sumOf { it.size.coerceAtLeast(0L) }
    val selectedFolder = state.mode == LocalPickerMode.UPLOAD &&
        markedCount == 0 &&
        selected?.isDirectory == true
    val primary: () -> Unit = {
        if (state.mode == LocalPickerMode.UPLOAD && selectedFolder) {
            selected?.let(onUploadFolder)
        } else {
            onConfirm()
        }
    }
    val ringClearancePx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val rowGapPx = with(LocalDensity.current) { 3.dp.roundToPx() }

    BackHandler(onBack = onBack)
    LaunchedEffect(state.entries.size) { state.clamp(state.entries.size) }
    LaunchedEffect(roots.size) { state.clampRail(roots.size) }

    // Same minimal-scroll rule as the remote list: only move when the row (plus its focus ring)
    // is not fully visible, and never re-top a row that is already on screen.
    LaunchedEffect(state.index, state.entries.size, state.region, state.authPrompt) {
        if (state.authPrompt || state.region != LocalPickerRegion.LIST || state.entries.isEmpty()) {
            return@LaunchedEffect
        }
        val target = state.index.coerceIn(0, state.entries.lastIndex)
        val layout = listState.layoutInfo
        val visible = layout.visibleItemsInfo.firstOrNull { it.index == target }
        val clearance = layout.afterContentPadding.coerceAtLeast(ringClearancePx)

        suspend fun settle() {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == target } ?: return
            val above = (item.offset - clearance) - info.viewportStartOffset
            val below = (item.offset + item.size + clearance) - info.viewportEndOffset
            val delta = when {
                above < 0 -> above
                below > 0 -> below
                else -> 0
            }
            if (delta != 0) listState.animateScrollBy(delta.toFloat())
        }

        if (visible != null) {
            runCatching { settle() }
            return@LaunchedEffect
        }
        val first = layout.visibleItemsInfo.firstOrNull()
        val last = layout.visibleItemsInfo.lastOrNull()
        if (first == null || last == null) return@LaunchedEffect
        val stride = first.size + rowGapPx
        val delta = if (target < first.index) {
            (target - first.index) * stride + (first.offset - clearance - layout.viewportStartOffset)
        } else {
            (target - last.index) * stride +
                (last.offset + last.size + clearance - layout.viewportEndOffset)
        }
        runCatching {
            listState.animateScrollBy(delta.toFloat())
            settle()
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(LumaColors.Bg)
            .lumaPageEnter(),
    ) {
        LocalHeader(
            title = if (state.mode == LocalPickerMode.UPLOAD) "选择本地文件" else "选择保存位置",
            mode = state.mode,
            onBack = onBack,
            onRefresh = onRefresh,
        )
        val message = state.error ?: state.notice
        if (message != null) {
            DuoBanner(
                text = message,
                tone = if (state.error != null) BannerTone.Error else BannerTone.Info,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        if (state.authPrompt) {
            AuthPrompt(
                state = state,
                onGrantFolder = onGrantFolder,
                onUseApp = { onSelectRoot(LocalRootKind.APP) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LocalRail(
                    roots = roots,
                    state = state,
                    onSelectRoot = onSelectRoot,
                    markedCount = markedCount,
                    markedSize = markedSize,
                    modifier = Modifier.width(112.dp).fillMaxHeight(),
                )
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    LocalPathBar(
                        path = currentPath,
                        focused = state.region == LocalPickerRegion.PATH,
                        onRefresh = onRefresh,
                    )
                    Spacer(Modifier.height(5.dp))
                    LocalListCard(
                        state = state,
                        entries = state.entries,
                        selectedIndex = selectedIndex,
                        listState = listState,
                        onSelect = onSelect,
                        onOpen = onOpen,
                        onToggleMark = onToggleMark,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
                LocalDetail(
                    state = state,
                    selected = selected,
                    markedCount = markedCount,
                    selectedFolder = selectedFolder,
                    keys = keys,
                    onOpen = onOpen,
                    onToggleMark = onToggleMark,
                    onPrimary = primary,
                    modifier = Modifier.width(156.dp).fillMaxHeight(),
                )
            }
        }
        LocalFooter(state, keys)
    }
}

/* ------------------------------------------------------------------ header */

@Composable
private fun LocalHeader(
    title: String,
    mode: LocalPickerMode,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(9.dp))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                contentDescription = "返回",
                tint = LumaColors.Secondary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            title,
            style = LumaType.titleL.copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
            color = LumaColors.Text,
            modifier = Modifier.weight(1f),
        )
        Row(
            Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                .clickable(onClick = onRefresh)
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                if (mode == LocalPickerMode.UPLOAD) Icons.Outlined.Upload else Icons.Outlined.Download,
                contentDescription = null,
                tint = LumaColors.Accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                if (mode == LocalPickerMode.UPLOAD) "上传" else "下载",
                style = LumaType.caption,
                color = LumaColors.Secondary,
            )
        }
    }
}

/* -------------------------------------------------------------------- rail */

@Composable
private fun LocalRail(
    roots: List<LocalRootKind>,
    state: LocalFilesUiState,
    onSelectRoot: (LocalRootKind) -> Unit,
    markedCount: Int,
    markedSize: Long,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, LumaShapes.card)
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Text(
            "位置",
            style = LumaType.micro.copy(letterSpacing = 1.sp),
            color = LumaColors.Tertiary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(5.dp))
        roots.forEachIndexed { index, root ->
            val focused = state.region == LocalPickerRegion.RAIL && state.railIndex == index
            val active = state.current?.root == root
            LocalRailRow(
                icon = when (root) {
                    LocalRootKind.DOWNLOADS -> Icons.Outlined.Download
                    LocalRootKind.APP -> Icons.Outlined.Smartphone
                    LocalRootKind.AUTHORIZED -> Icons.Outlined.FolderOpen
                },
                label = localRootLabel(root),
                detail = localRootDetail(root, state.treeAvailable),
                focused = focused,
                active = active,
                onClick = {
                    state.region = LocalPickerRegion.RAIL
                    state.railIndex = index
                    onSelectRoot(root)
                },
            )
        }
        Spacer(Modifier.weight(1f))
        if (state.mode == LocalPickerMode.UPLOAD) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(LumaColors.Surface2)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    "已选",
                    style = LumaType.micro.copy(letterSpacing = 0.8.sp),
                    color = LumaColors.Tertiary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (markedCount > 0) "$markedCount 个 · ${formatLocalSize(markedSize)}" else "尚未选择",
                    style = LumaType.caption,
                    color = if (markedCount > 0) LumaColors.Text else LumaColors.Tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LocalRailRow(
    icon: ImageVector,
    label: String,
    detail: String,
    focused: Boolean,
    active: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .gamepadFocusRing(focused, 7.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) LumaColors.AccentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (active) LumaColors.Accent else LumaColors.Secondary,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = LumaType.bodyM.copy(fontSize = 12.sp),
                color = if (active) LumaColors.Text else LumaColors.Secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                detail,
                style = LumaType.micro,
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun localRootLabel(root: LocalRootKind): String = when (root) {
    LocalRootKind.DOWNLOADS -> "下载文件夹"
    LocalRootKind.APP -> "应用目录"
    LocalRootKind.AUTHORIZED -> "授权文件夹"
}

private fun localRootDetail(root: LocalRootKind, treeAvailable: Boolean): String = when (root) {
    LocalRootKind.DOWNLOADS -> "DuoRemote"
    LocalRootKind.APP -> "免授权"
    LocalRootKind.AUTHORIZED -> if (treeAvailable) "已授权" else "需授权"
}

/* -------------------------------------------------------------------- path */

@Composable
private fun LocalPathBar(
    path: String,
    focused: Boolean,
    onRefresh: () -> Unit,
) {
    val ring = focusRingAmount(focused)
    Row(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .gamepadFocusRing(ring, 7.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
            .clickable(onClick = onRefresh)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.FolderOpen,
            contentDescription = null,
            tint = LumaColors.Accent,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            path.ifBlank { "本机文件" },
            style = LumaType.caption,
            color = LumaColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onRefresh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Refresh,
                contentDescription = "刷新",
                tint = LumaColors.Accent,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/* -------------------------------------------------------------------- list */

@Composable
private fun LocalListCard(
    state: LocalFilesUiState,
    entries: List<LocalEntry>,
    selectedIndex: Int,
    listState: LazyListState,
    onSelect: (Int) -> Unit,
    onOpen: (LocalEntry) -> Unit,
    onToggleMark: (LocalEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .gamepadFocusRing(
                state.region == LocalPickerRegion.LIST && entries.isEmpty(),
                10.dp,
            )
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, LumaShapes.card),
    ) {
        Row(
            Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("名称", style = LumaType.micro, color = LumaColors.Tertiary, modifier = Modifier.weight(1f))
            Text(
                "大小",
                style = LumaType.micro,
                color = LumaColors.Tertiary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(56.dp),
            )
            Text(
                "修改时间",
                style = LumaType.micro,
                color = LumaColors.Tertiary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(76.dp),
            )
            Spacer(Modifier.width(18.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(LumaColors.Outline))
        when {
            state.loading && entries.isEmpty() -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = LumaColors.Accent,
                    strokeWidth = 2.dp,
                )
            }

            entries.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = LumaColors.Tertiary,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (state.loading) "正在读取…" else "此文件夹为空",
                        style = LumaType.bodyM,
                        color = LumaColors.Tertiary,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${LocalDuoKeys.current.back} 返回 · ← 位置 · ↑ 路径",
                        style = LumaType.micro,
                        color = LumaColors.Tertiary,
                    )
                }
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(
                    items = entries,
                    key = { index, entry -> "${entry.path}:${entry.name}:$index" },
                ) { index, entry ->
                    LocalEntryRow(
                        entry = entry,
                        index = index,
                        selectedIndex = selectedIndex,
                        focusedRegion = state.region,
                        marked = state.isMarked(entry),
                        showMarks = state.mode == LocalPickerMode.UPLOAD,
                        onSelect = onSelect,
                        onOpen = onOpen,
                        onToggleMark = onToggleMark,
                    )
                }
                item(key = "__bottom-gap") {
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalEntryRow(
    entry: LocalEntry,
    index: Int,
    selectedIndex: Int,
    focusedRegion: LocalPickerRegion,
    marked: Boolean,
    showMarks: Boolean,
    onSelect: (Int) -> Unit,
    onOpen: (LocalEntry) -> Unit,
    onToggleMark: (LocalEntry) -> Unit,
) {
    val cursor = index == selectedIndex
    val focused = focusedRegion == LocalPickerRegion.LIST && cursor
    val selectedAmount by animateFloatAsState(
        targetValue = if (cursor) 1f else 0f,
        animationSpec = tween(if (cursor) LumaMotion.Select else LumaMotion.ValueOut),
        label = "local-selected",
    )
    val ringAmount by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(if (focused) LumaMotion.ValueIn else LumaMotion.ValueOut),
        label = "local-ring",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .gamepadFocusRing(ringAmount, 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(LumaColors.Surface2.copy(alpha = selectedAmount))
            .combinedClickable(
                onClick = { onSelect(index) },
                onDoubleClick = {
                    onSelect(index)
                    if (entry.isDirectory) onOpen(entry) else onToggleMark(entry)
                },
            )
            .padding(start = 8.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(2.dp)
                .height(22.dp)
                .background(
                    LumaColors.Accent.copy(alpha = selectedAmount),
                    RoundedCornerShape(1.dp),
                ),
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            if (entry.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
            contentDescription = null,
            tint = if (entry.isDirectory) LumaColors.Accent else LumaColors.Secondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                style = LumaType.bodyL.copy(
                    fontSize = 13.sp,
                    fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal,
                ),
                color = LumaColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (entry.isDirectory) "文件夹" else localFileExtension(entry),
                style = LumaType.micro,
                color = LumaColors.Tertiary,
                maxLines = 1,
            )
        }
        Text(
            if (entry.isDirectory) "—" else formatLocalSize(entry.size),
            style = LumaType.caption,
            color = LumaColors.Secondary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(56.dp),
        )
        Text(
            formatLocalTime(entry.modifiedTime),
            style = LumaType.caption,
            color = LumaColors.Tertiary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(76.dp),
        )
        Box(
            Modifier
                .width(18.dp)
                .clickable {
                    onSelect(index)
                    if (!entry.isDirectory) onToggleMark(entry)
                },
            contentAlignment = Alignment.Center,
        ) {
            if (showMarks && !entry.isDirectory && marked) {
                Box(
                    Modifier
                        .size(14.dp)
                        .background(LumaColors.Accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = "已选择",
                        tint = LumaColors.OnAccent,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ detail */

@Composable
private fun LocalDetail(
    state: LocalFilesUiState,
    selected: LocalEntry?,
    markedCount: Int,
    selectedFolder: Boolean,
    keys: com.sour.duoremote.ui.luma.DuoKeys.Labels,
    onOpen: (LocalEntry) -> Unit,
    onToggleMark: (LocalEntry) -> Unit,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val folder = selected?.isDirectory == true
    val title = selected?.name ?: "未选择项目"
    val subtitle = when {
        selected == null -> "用方向键在列表中选择"
        folder -> "文件夹"
        else -> "${localFileExtension(selected)} · ${formatLocalSize(selected.size)}"
    }
    val primaryLabel = when {
        state.mode == LocalPickerMode.DOWNLOAD -> "保存到此文件夹"
        markedCount > 0 -> "上传已选 $markedCount 个"
        selectedFolder -> "上传此文件夹"
        selected != null && !folder -> "上传选中文件"
        else -> "上传"
    }
    val primaryEnabled = state.mode == LocalPickerMode.DOWNLOAD ||
        markedCount > 0 || selected != null
    Column(
        modifier
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, LumaShapes.card),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                "当前焦点",
                style = LumaType.micro.copy(letterSpacing = 1.sp),
                color = LumaColors.Tertiary,
            )
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (folder) LumaColors.AccentSoft else LumaColors.Surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when {
                            selected == null -> Icons.Outlined.FolderOpen
                            folder -> Icons.Outlined.Folder
                            else -> Icons.AutoMirrored.Outlined.InsertDriveFile
                        },
                        contentDescription = null,
                        tint = if (folder) LumaColors.Accent else LumaColors.Secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = LumaType.titleM.copy(fontSize = 15.sp),
                        color = if (selected != null) LumaColors.Text else LumaColors.Tertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = LumaType.caption,
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(LumaColors.Outline))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            DetailFact("位置", state.current?.label ?: "—")
            DetailFact("修改时间", selected?.let { formatLocalTime(it.modifiedTime) } ?: "—")
            DetailFact(
                "标记",
                if (state.mode == LocalPickerMode.UPLOAD) {
                    if (markedCount > 0) "已选 $markedCount 个" else "未选择"
                } else {
                    "保存目标"
                },
            )
        }
        Spacer(Modifier.weight(1f))
        Column(
            Modifier.fillMaxWidth().padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (folder) {
                DetailActionButton(
                    label = "打开此文件夹",
                    icon = Icons.Outlined.FolderOpen,
                    key = "",
                    focused = state.region == LocalPickerRegion.ACTIONS && state.actionIndex == 0,
                    onClick = { selected?.let(onOpen) },
                )
            }
            if (state.mode == LocalPickerMode.UPLOAD && !folder && selected != null) {
                DetailActionButton(
                    label = if (state.isMarked(selected)) "取消选择" else "加入上传列表",
                    icon = Icons.Outlined.Check,
                    key = keys.action,
                    focused = state.region == LocalPickerRegion.ACTIONS && state.actionIndex == 0,
                    onClick = { onToggleMark(selected) },
                )
            }
            DetailActionButton(
                label = primaryLabel,
                icon = if (state.mode == LocalPickerMode.DOWNLOAD) Icons.Outlined.Download else Icons.Outlined.Upload,
                key = "",
                primary = true,
                enabled = primaryEnabled,
                focused = state.region == LocalPickerRegion.ACTIONS &&
                    state.actionIndex == if (state.mode == LocalPickerMode.DOWNLOAD) 0 else 1,
                onClick = onPrimary,
            )
        }
    }
}

@Composable
private fun DetailFact(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = LumaType.caption, color = LumaColors.Tertiary)
        Spacer(Modifier.width(10.dp))
        Text(
            value,
            style = LumaType.caption,
            color = LumaColors.Secondary,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DetailActionButton(
    label: String,
    icon: ImageVector,
    key: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    focused: Boolean = false,
    onClick: () -> Unit,
) {
    val ring = focusRingAmount(focused)
    Row(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .gamepadFocusRing(ring, 9.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    !enabled -> LumaColors.Surface2.copy(alpha = 0.5f)
                    primary -> LumaColors.Accent
                    else -> LumaColors.Surface2
                },
            )
            .border(
                1.dp,
                when {
                    primary -> LumaColors.Accent
                    else -> LumaColors.Outline
                },
                RoundedCornerShape(8.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = when {
                !enabled -> LumaColors.Tertiary
                primary -> LumaColors.OnAccent
                else -> LumaColors.Secondary
            },
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = LumaType.bodyM.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = when {
                !enabled -> LumaColors.Tertiary
                primary -> LumaColors.OnAccent
                else -> LumaColors.Text
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (key.isNotBlank()) {
            Text(
                key,
                style = LumaType.micro,
                color = when {
                    !enabled -> LumaColors.Tertiary
                    primary -> LumaColors.OnAccent.copy(alpha = 0.72f)
                    else -> LumaColors.Tertiary
                },
            )
        }
    }
}

/* ------------------------------------------------------------------- auth */

@Composable
private fun AuthPrompt(
    state: LocalFilesUiState,
    onGrantFolder: () -> Unit,
    onUseApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .padding(horizontal = 24.dp)
                .clip(LumaShapes.card)
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, LumaShapes.card)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(
                Icons.Outlined.Folder,
                contentDescription = null,
                tint = LumaColors.Accent,
                modifier = Modifier.size(34.dp),
            )
            Text("授权一个文件夹", style = LumaType.titleM, color = LumaColors.Text)
            Text(
                "只需选择一次，之后浏览、上传、下载都在应用内完成。建议新建一个专用文件夹，只放需要传输的文件。首次授权会短暂打开系统页面；不授权也可以使用无需权限的应用目录。",
                style = LumaType.caption,
                color = LumaColors.Secondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            DuoBanner(
                text = if (state.mode == LocalPickerMode.DOWNLOAD) {
                    "下载将保存到所选文件夹"
                } else {
                    "上传可从所选文件夹读取"
                },
                tone = BannerTone.Info,
            )
            DetailActionButton(
                label = "选择文件夹授权",
                icon = Icons.Outlined.FolderOpen,
                key = "",
                primary = true,
                focused = state.authChoice == 0,
                onClick = onGrantFolder,
            )
            DetailActionButton(
                label = "使用应用目录",
                icon = Icons.Outlined.Smartphone,
                key = "",
                focused = state.authChoice == 1,
                onClick = onUseApp,
            )
        }
    }
}

/* ----------------------------------------------------------------- footer */

@Composable
private fun LocalFooter(state: LocalFilesUiState, keys: com.sour.duoremote.ui.luma.DuoKeys.Labels) {
    Row(
        Modifier.fillMaxWidth().height(22.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                state.authPrompt ->
                    "↑↓ 选择 · ${keys.confirm} 确认 · ${keys.back} 返回"

                state.mode == LocalPickerMode.UPLOAD ->
                    "${keys.confirm} 确定 · ${keys.back} 返回 · ${keys.action} 多选 · " +
                        "←→ 切区域 · ↑↓ 移动"

                else -> "${keys.confirm} 确定 · ${keys.back} 返回 · ←→ 切区域 · ↑↓ 移动"
            },
            style = LumaType.micro,
            color = LumaColors.Tertiary,
            maxLines = 1,
        )
    }
}

private fun localFileExtension(entry: LocalEntry): String {
    val name = entry.name
    val dot = name.lastIndexOf('.')
    return if (dot in 1 until name.length - 1) {
        name.substring(dot + 1).uppercase(Locale.US) + " 文件"
    } else {
        "文件"
    }
}

private fun formatLocalSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1.0) return "$bytes B"
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.1f GB", mb / 1024.0)
}

private fun formatLocalTime(seconds: Long): String {
    if (seconds <= 0L) return "—"
    return runCatching {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(seconds * 1000))
    }.getOrDefault("—")
}
