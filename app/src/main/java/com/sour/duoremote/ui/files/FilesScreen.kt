package com.sour.duoremote.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
import com.sour.duoremote.ui.components.DuoBanner
import com.sour.duoremote.ui.components.focusRingAmount
import com.sour.duoremote.ui.components.gamepadFocusRing
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.lumaPageEnter
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaType
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bottom-panel remote file console (design direction A). Three columns — rail, listing and
 * details — plus a command bar, with one logical cursor per region. Local selection is handled
 * by [LocalPickerScreen] so transfers never start the system DocumentsUI; this screen only
 * raises upload/download intents to MainActivity.
 */
@Composable
fun FilesScreen(
    state: FileTransferState,
    ui: FilesUiState,
    onList: (String) -> Unit,
    onConfirmPath: () -> Unit,
    onClose: () -> Unit,
    onUpload: () -> Unit,
    onDownload: (List<FileEntry>) -> Unit,
    onDownloadFolder: (FileEntry) -> Unit,
    onOpenTransfer: () -> Unit,
    onDeleteTransfer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = state.entries
    val selectedIndex = ui.index.coerceIn(0, maxOf(0, entries.size - 1))
    val selected = entries.getOrNull(selectedIndex)
    val markedCount = ui.marked.size
    val markedSize = ui.markedEntries.sumOf { it.size }
    val parent = state.parentPath()
    val railItems = filesRailItems(state.drives)
    val detailActions = filesDetailActions(selected)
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

    LaunchedEffect(entries.size) { ui.clamp(entries.size) }
    LaunchedEffect(state.drives) { ui.clampRail(state.drives) }
    LaunchedEffect(state.transfer?.id) { ui.clampQueue(if (state.transfer == null) 0 else 1) }

    fun open(path: String) {
        ui.error = null
        ui.select(0)
        onList(path)
    }

    fun downloadSelection() {
        ui.error = null
        when {
            markedCount > 0 -> onDownload(ui.markedEntries)
            selected == null -> ui.error = "请选择一个文件"
            selected.isDirectory -> onDownloadFolder(selected)
            else -> onDownload(listOf(selected))
        }
    }

    fun toggleMark() {
        val entry = selected
        when {
            entry == null -> ui.error = "请选择一个文件"
            entry.isDirectory -> ui.error = "只能多选文件"
            else -> ui.toggleMarked(entry)
        }
    }

    val back: () -> Unit = {
        when {
            ui.region == FilesRegion.ACTIONS ||
                ui.region == FilesRegion.TABS ||
                ui.region == FilesRegion.PATH -> {
                ui.region = FilesRegion.LIST
            }

            ui.tab == FilesTab.QUEUE -> {
                ui.tab = FilesTab.BROWSE
                ui.tabCursor = 0
                ui.region = FilesRegion.LIST
            }

            parent != null -> open(parent)
            else -> onClose()
        }
    }
    BackHandler(onBack = back)

    fun runDetail(action: FilesDetailAction) {
        ui.error = null
        when (action) {
            FilesDetailAction.OPEN -> when {
                selected == null -> onList(state.path)
                selected.isDirectory -> open(
                    selected.fullPath.ifBlank {
                        FileTransferState.childOf(state.path, selected.name)
                    },
                )

                else -> Unit
            }

            FilesDetailAction.DOWNLOAD -> when {
                selected == null -> ui.error = "请选择一个文件"
                selected.isDirectory -> onDownloadFolder(selected)
                else -> onDownload(listOf(selected))
            }

            FilesDetailAction.MARK -> toggleMark()
            FilesDetailAction.UPLOAD -> onUpload()
        }
    }

    fun runRail(item: FilesRailItem) {
        ui.error = null
        when (item) {
            is FilesRailItem.Drive -> open(item.path)
            FilesRailItem.Local -> onUpload()
            FilesRailItem.Path -> ui.openPathEditor(state.path)
        }
    }

    fun switchTab(tab: FilesTab) {
        ui.tab = tab
        ui.tabCursor = if (tab == FilesTab.BROWSE) 0 else 1
        ui.actionIndex = 0
        if (tab == FilesTab.QUEUE) ui.queueIndex = 0
    }

    val listState = rememberLazyListState()
    val ringClearancePx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val rowGapPx = with(LocalDensity.current) { 3.dp.roundToPx() }
    LaunchedEffect(ui.index, ui.region, entries.size, ui.tab) {
        if (ui.tab != FilesTab.BROWSE || ui.region != FilesRegion.LIST || entries.isEmpty()) {
            return@LaunchedEffect
        }
        val target = ui.index.coerceIn(0, entries.lastIndex)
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
        // Target is just outside the viewport: move by the estimated row distance, then
        // settle against the real layout so the ring is never clipped.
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
        FilesHeader(
            transfer = state.transfer,
            onBack = back,
            onQueue = { switchTab(FilesTab.QUEUE) },
        )
        val message = ui.error ?: state.error ?: ui.notice ?: state.notice
        if (message != null) {
            DuoBanner(
                text = message,
                tone = if (ui.error != null || state.error != null) BannerTone.Error else BannerTone.Info,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilesRail(
                path = state.path,
                railItems = railItems,
                ui = ui,
                markedCount = markedCount,
                markedSize = markedSize,
                onActivate = ::runRail,
                modifier = Modifier.width(112.dp).fillMaxHeight(),
            )
            Column(Modifier.weight(1f).fillMaxHeight()) {
                FilesListTop(
                    tab = ui.tab,
                    count = if (ui.tab == FilesTab.QUEUE) {
                        if (state.transfer == null) 0 else 1
                    } else {
                        entries.size
                    },
                    region = ui.region,
                    tabCursor = ui.tabCursor,
                    onTab = {
                        switchTab(it)
                        ui.region = FilesRegion.TABS
                    },
                    onRefresh = {
                        ui.tabCursor = 2
                        ui.region = FilesRegion.TABS
                        onList(state.path)
                    },
                )
                Spacer(Modifier.height(5.dp))
                FilesPathBar(
                    path = state.path,
                    focused = ui.region == FilesRegion.PATH,
                    onPath = { ui.openPathEditor(state.path) },
                )
                Spacer(Modifier.height(5.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LumaTabTransition(
                        index = ui.tab.ordinal,
                        modifier = Modifier.fillMaxSize(),
                    ) { index ->
                        when (FilesTab.entries.getOrElse(index) { FilesTab.BROWSE }) {
                            FilesTab.BROWSE -> FileListCard(
                                state = state,
                                entries = entries,
                                selectedIndex = selectedIndex,
                                ui = ui,
                                listState = listState,
                                onSelect = { selected ->
                                    ui.region = FilesRegion.LIST
                                    ui.select(selected)
                                },
                                onOpen = ::open,
                                onDownload = { onDownload(listOf(it)) },
                                onToggleMark = ui::toggleMarked,
                                modifier = Modifier.fillMaxSize(),
                            )

                            FilesTab.QUEUE -> QueueCard(
                                state = state,
                                selected = ui.queueIndex == 0,
                                focused = ui.region == FilesRegion.LIST && state.transfer == null,
                                onSelect = {
                                    ui.region = FilesRegion.LIST
                                    ui.queueIndex = 0
                                },
                                onOpen = onOpenTransfer,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
            FilesDetail(
                state = state,
                ui = ui,
                selected = selected,
                actions = detailActions,
                onAction = ::runDetail,
                onOpenTransfer = onOpenTransfer,
                onDeleteTransfer = onDeleteTransfer,
                modifier = Modifier.width(156.dp).fillMaxHeight(),
            )
        }
        FilesFooter(ui.tab)
    }

    if (ui.pathEditorOpen) {
        PathEditorOverlay(
            ui = ui,
            focusRequester = pathFocus,
            onConfirm = onConfirmPath,
        )
    }
}

/* ------------------------------------------------------------------ header */

@Composable
private fun FilesHeader(
    transfer: ActiveTransfer?,
    onBack: () -> Unit,
    onQueue: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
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
        Column(Modifier.weight(1f)) {
            Text(
                "文件传输",
                style = LumaType.titleL.copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
                color = LumaColors.Text,
            )
        }
        Spacer(Modifier.width(10.dp))
        Row(
            Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                .clickable(onClick = onQueue)
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(
                        if (transfer != null) LumaColors.Accent else LumaColors.Tertiary,
                        CircleShape,
                    ),
            )
            Text(
                transfer?.let(::statusLabel) ?: "暂无传输",
                style = LumaType.caption,
                color = if (transfer != null) LumaColors.Secondary else LumaColors.Tertiary,
                maxLines = 1,
                modifier = Modifier.widthIn(max = 160.dp),
            )
            if (transfer != null) {
                Box(
                    Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(LumaColors.Outline),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(transfer.progress.coerceIn(0f, 1f))
                            .height(4.dp)
                            .background(LumaColors.Accent),
                    )
                }
                Text(
                    "${(transfer.progress * 100).toInt()}%",
                    style = LumaType.caption.copy(fontFeatureSettings = "tnum"),
                    color = LumaColors.Accent,
                )
            }
        }
    }
}

/** Current remote folder, shown above the listing; the left rail only holds fixed drives. */
@Composable
private fun FilesPathBar(
    path: String,
    focused: Boolean,
    onPath: () -> Unit,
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
            .clickable(onClick = onPath)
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
            path,
            style = LumaType.caption,
            color = LumaColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
    }
}

/* -------------------------------------------------------------------- rail */

@Composable
private fun FilesRail(
    path: String,
    railItems: List<FilesRailItem>,
    ui: FilesUiState,
    markedCount: Int,
    markedSize: Long,
    onActivate: (FilesRailItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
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
            railItems.forEachIndexed { index, item ->
                val focused = ui.region == FilesRegion.RAIL && ui.railIndex == index
                val active = item is FilesRailItem.Drive &&
                    path.substringBefore('\\').equals(
                        item.path.trimEnd('\\'),
                        ignoreCase = true,
                    )
                FilesRailRow(
                    icon = when (item) {
                        is FilesRailItem.Drive -> Icons.Outlined.Storage
                        FilesRailItem.Local -> Icons.Outlined.Smartphone
                        FilesRailItem.Path -> Icons.Outlined.FolderOpen
                    },
                    label = when (item) {
                        is FilesRailItem.Drive -> item.path.trimEnd('\\')
                        FilesRailItem.Local -> "本机文件"
                        FilesRailItem.Path -> "跳转路径"
                    },
                    focused = focused,
                    active = active,
                    onClick = {
                        ui.region = FilesRegion.RAIL
                        ui.railIndex = index
                        onActivate(item)
                    },
                )
            }
            Spacer(Modifier.weight(1f))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(LumaColors.Surface2)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    "已标记",
                    style = LumaType.micro.copy(letterSpacing = 0.8.sp),
                    color = LumaColors.Tertiary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (markedCount > 0) "$markedCount 个 · ${formatSize(markedSize)}" else "尚未标记",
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
private fun FilesRailRow(
    icon: ImageVector,
    label: String,
    focused: Boolean,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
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
        Text(
            label,
            style = LumaType.bodyM.copy(fontSize = 12.sp),
            color = if (active) LumaColors.Text else LumaColors.Secondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
    }
}

/* -------------------------------------------------------------------- list */

@Composable
private fun FilesListTop(
    tab: FilesTab,
    count: Int,
    region: FilesRegion,
    tabCursor: Int,
    onTab: (FilesTab) -> Unit,
    onRefresh: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(38.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(9.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            FilesTab.entries.forEach { item ->
                val active = item == tab
                val focused = region == FilesRegion.TABS && tabCursor == item.ordinal
                val ring = focusRingAmount(focused)
                Row(
                    Modifier
                        .height(30.dp)
                        .gamepadFocusRing(ring, 7.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) LumaColors.AccentSoft else Color.Transparent)
                        .clickable { onTab(item) }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        item.label,
                        style = LumaType.bodyM.copy(
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (active) LumaColors.Accent else LumaColors.Secondary,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "$count 项",
            style = LumaType.caption,
            color = LumaColors.Tertiary,
        )
        val refreshRing = focusRingAmount(region == FilesRegion.TABS && tabCursor == 2)
        Row(
            Modifier
                .height(30.dp)
                .gamepadFocusRing(refreshRing, 7.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
                .clickable(onClick = onRefresh)
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                Icons.Outlined.Refresh,
                contentDescription = "刷新",
                tint = LumaColors.Secondary,
                modifier = Modifier.size(14.dp),
            )
            Text("刷新", style = LumaType.caption, color = LumaColors.Secondary)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListCard(
    state: FileTransferState,
    entries: List<FileEntry>,
    selectedIndex: Int,
    ui: FilesUiState,
    listState: LazyListState,
    onSelect: (Int) -> Unit,
    onOpen: (String) -> Unit,
    onDownload: (FileEntry) -> Unit,
    onToggleMark: (FileEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .gamepadFocusRing(ui.region == FilesRegion.LIST && entries.isEmpty(), 10.dp)
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, LumaShapes.card),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "名称",
                style = LumaType.micro,
                color = LumaColors.Tertiary,
                modifier = Modifier.weight(1f),
            )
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
                        Icons.Outlined.FolderOpen,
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
                    key = { index, entry -> "${entry.fullPath}:${entry.name}:$index" },
                ) { index, entry ->
                    val cursor = index == selectedIndex
                    val focused = ui.region == FilesRegion.LIST && cursor
                    val selectedAmount by animateFloatAsState(
                        targetValue = if (cursor) 1f else 0f,
                        animationSpec = tween(
                            if (cursor) LumaMotion.Select else LumaMotion.ValueOut,
                        ),
                        label = "file-selected",
                    )
                    val ringAmount by animateFloatAsState(
                        targetValue = if (focused) 1f else 0f,
                        animationSpec = tween(
                            if (focused) LumaMotion.ValueIn else LumaMotion.ValueOut,
                        ),
                        label = "file-ring",
                    )
                    val marked = ui.isMarked(entry)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .gamepadFocusRing(ringAmount, 8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(LumaColors.Surface2.copy(alpha = selectedAmount))
                            .combinedClickable(
                                onClick = { onSelect(index) },
                                onDoubleClick = {
                                    onSelect(index)
                                    if (entry.isDirectory) {
                                        onOpen(
                                            entry.fullPath.ifBlank {
                                                FileTransferState.childOf(state.path, entry.name)
                                            },
                                        )
                                    } else {
                                        onDownload(entry)
                                    }
                                },
                            )
                            .padding(start = 8.dp, end = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Always reserve the marker slot so rows never shift horizontally
                        // when the cursor moves; only its tint cross-fades.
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
                            if (entry.isDirectory) {
                                Icons.Outlined.Folder
                            } else {
                                Icons.AutoMirrored.Outlined.InsertDriveFile
                            },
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
                                fileMeta(entry),
                                style = LumaType.micro,
                                color = LumaColors.Tertiary,
                                maxLines = 1,
                            )
                        }
                        Text(
                            if (entry.isDirectory) "—" else formatSize(entry.size),
                            style = LumaType.caption,
                            color = LumaColors.Secondary,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.width(56.dp),
                        )
                        Text(
                            formatTime(entry.modifiedTime),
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
                                    onToggleMark(entry)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (marked) {
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .background(LumaColors.Accent, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.Check,
                                        contentDescription = "已标记",
                                        tint = LumaColors.OnAccent,
                                        modifier = Modifier.size(10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                // Real scrollable space after the last row so its focus ring can clear the
                // card edge; content padding alone does not extend the scroll range.
                item(key = "__bottom-gap") {
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun QueueCard(
    state: FileTransferState,
    selected: Boolean,
    focused: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .gamepadFocusRing(focused, 10.dp)
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, LumaShapes.card)
            .padding(8.dp),
    ) {
        val transfer = state.transfer
        if (transfer == null) {
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.Download,
                        contentDescription = null,
                        tint = LumaColors.Tertiary,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("暂无传输任务", style = LumaType.bodyM, color = LumaColors.Tertiary)
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .gamepadFocusRing(selected, 8.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(LumaColors.Surface2)
                    .border(
                        1.dp,
                        if (selected) {
                            LumaColors.Accent.copy(alpha = 0.5f)
                        } else {
                            LumaColors.Outline
                        },
                        RoundedCornerShape(9.dp),
                )
                .clickable {
                    onSelect()
                    onOpen()
                }
                .padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (transfer.kind == TransferKind.UPLOAD) {
                            Icons.Outlined.Upload
                        } else {
                            Icons.Outlined.Download
                        },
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
                            "${if (transfer.kind == TransferKind.UPLOAD) "上传" else "下载"} · ${statusLabel(transfer)}",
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
                        style = LumaType.bodyL.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = LumaColors.Accent,
                    )
                }
                Spacer(Modifier.height(9.dp))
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
            Spacer(Modifier.weight(1f))
            Text(
                "同一时间只支持一个传输任务；断开连接会中止当前任务。",
                style = LumaType.caption,
                color = LumaColors.Tertiary,
            )
        }
    }
}

/* ------------------------------------------------------------------ detail */

@Composable
private fun FilesDetail(
    state: FileTransferState,
    ui: FilesUiState,
    selected: FileEntry?,
    actions: List<FilesDetailAction>,
    onAction: (FilesDetailAction) -> Unit,
    onOpenTransfer: () -> Unit,
    onDeleteTransfer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keys = LocalDuoKeys.current
    val queueMode = ui.tab == FilesTab.QUEUE
    val transfer = state.transfer
    val title = if (queueMode) transfer?.name ?: "队列为空" else selected?.name ?: "未选择项目"
    val subtitle = if (queueMode) {
        if (transfer == null) {
            "暂无传输任务"
        } else {
            "${if (transfer.kind == TransferKind.UPLOAD) "上传" else "下载"} · ${statusLabel(transfer)}"
        }
    } else {
        when {
            selected == null -> "用方向键在列表中选择"
            selected.isDirectory -> "文件夹"
            else -> "${fileExtension(selected)} 文件 · ${formatSize(selected.size)}"
        }
    }
    Column(
        modifier
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, LumaShapes.card),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                if (queueMode) "传输详情" else "当前焦点",
                style = LumaType.micro.copy(letterSpacing = 1.sp),
                color = LumaColors.Tertiary,
            )
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            when {
                                queueMode && transfer != null -> LumaColors.Surface2
                                selected?.isDirectory == true -> LumaColors.AccentSoft
                                else -> LumaColors.Surface2
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when {
                            queueMode -> if (transfer?.kind == TransferKind.UPLOAD) {
                                Icons.Outlined.Upload
                            } else {
                                Icons.Outlined.Download
                            }

                            selected == null -> Icons.Outlined.FolderOpen
                            selected.isDirectory -> Icons.Outlined.Folder
                            else -> Icons.AutoMirrored.Outlined.InsertDriveFile
                        },
                        contentDescription = null,
                        tint = when {
                            queueMode -> LumaColors.Accent
                            selected?.isDirectory == true -> LumaColors.Accent
                            else -> LumaColors.Secondary
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = LumaType.titleM.copy(fontSize = 15.sp),
                        color = if (queueMode || selected != null) LumaColors.Text else LumaColors.Tertiary,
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
            if (queueMode) {
                if (transfer != null) {
                    DetailFact("位置", "后台传输")
                    DetailFact("修改时间", "不阻塞浏览")
                    DetailFact("传输", statusLabel(transfer))
                }
            } else {
                DetailFact(
                    "位置",
                    selected?.let { parentLabel(it.fullPath.ifBlank { it.name }) } ?: parentLabel(state.path),
                )
                DetailFact("修改时间", selected?.let { formatTime(it.modifiedTime) } ?: "—")
                DetailFact("传输", transferStateFor(transfer, selected))
                DetailFact(
                    "标记",
                    if (selected != null && ui.isMarked(selected)) "已加入下载列表" else "未标记",
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Column(
            Modifier.fillMaxWidth().padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (queueMode) {
                if (transfer != null) {
                    DetailActionButton(
                        label = "打开",
                        icon = Icons.Outlined.OpenInNew,
                        key = "",
                        focused = ui.region == FilesRegion.ACTIONS && ui.actionIndex == 0,
                        onClick = onOpenTransfer,
                    )
                    DetailActionButton(
                        label = "删除记录",
                        icon = Icons.Outlined.Delete,
                        key = "",
                        danger = true,
                        focused = ui.region == FilesRegion.ACTIONS && ui.actionIndex == 1,
                        onClick = onDeleteTransfer,
                    )
                }
            } else {
                actions.forEachIndexed { index, action ->
                    DetailActionButton(
                        label = detailActionLabel(action, selected, selected != null && ui.isMarked(selected)),
                        icon = when (action) {
                            FilesDetailAction.OPEN -> Icons.Outlined.FolderOpen
                            FilesDetailAction.DOWNLOAD -> Icons.Outlined.Download
                            FilesDetailAction.MARK -> Icons.Outlined.Check
                            FilesDetailAction.UPLOAD -> Icons.Outlined.Upload
                        },
                        key = when (action) {
                            FilesDetailAction.MARK -> keys.action
                            else -> ""
                        },
                        primary = action == FilesDetailAction.DOWNLOAD,
                        focused = ui.region == FilesRegion.ACTIONS && ui.actionIndex == index,
                        onClick = { onAction(action) },
                    )
                }
            }
        }
        if (!queueMode && transfer != null) {
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(LumaColors.Surface2)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                transfer.name,
                                style = LumaType.caption.copy(fontWeight = FontWeight.Medium),
                                color = LumaColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${(transfer.progress * 100).toInt()}%",
                                style = LumaType.caption.copy(fontFeatureSettings = "tnum"),
                                color = LumaColors.Accent,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { transfer.progress },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = LumaColors.Accent,
                            trackColor = LumaColors.Outline,
                        )
                }
            }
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
    danger: Boolean = false,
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
            .background(if (primary) LumaColors.Accent else LumaColors.Surface2)
            .border(
                1.dp,
                when {
                    primary -> LumaColors.Accent
                    danger -> LumaColors.Error.copy(alpha = 0.45f)
                    else -> LumaColors.Outline
                },
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = when {
                primary -> LumaColors.OnAccent
                danger -> LumaColors.Error
                else -> LumaColors.Secondary
            },
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = LumaType.bodyM.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = when {
                primary -> LumaColors.OnAccent
                danger -> LumaColors.Error
                else -> LumaColors.Text
            },
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (key.isNotBlank()) {
            Text(
                key,
                style = LumaType.micro,
                color = if (primary) LumaColors.OnAccent.copy(alpha = 0.7f) else LumaColors.Tertiary,
            )
        }
    }
}

/* ------------------------------------------------------------------ footer */

@Composable
private fun FilesFooter(tab: FilesTab) {
    val keys = LocalDuoKeys.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (tab == FilesTab.BROWSE) {
            FooterHint(keys.confirm, "确定")
            FooterHint(keys.back, "返回")
            FooterHint(keys.action, "多选")
        } else {
            FooterHint(keys.confirm, "打开")
            FooterHint(keys.back, "返回")
        }
        Spacer(Modifier.weight(1f))
        Text(
            "←→ 切换区域 · ↑↓ 移动",
            style = LumaType.micro,
            color = LumaColors.Tertiary,
            maxLines = 1,
        )
    }
}

@Composable
private fun FooterHint(key: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        KeyCap(key)
        Spacer(Modifier.width(4.dp))
        Text(label, style = LumaType.micro, color = LumaColors.Tertiary, maxLines = 1)
    }
}

@Composable
private fun KeyCap(text: String) {
    Box(
        Modifier
            .height(15.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(LumaColors.Surface3)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = LumaType.micro.copy(fontWeight = FontWeight.Medium),
            color = LumaColors.Secondary,
            maxLines = 1,
        )
    }
}

/* ------------------------------------------------------------- path dialog */

@Composable
private fun PathEditorOverlay(
    ui: FilesUiState,
    focusRequester: FocusRequester,
    onConfirm: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(LumaMotion.OverlayIn),
        label = "path-overlay-in",
    )
    Box(
        Modifier
            .fillMaxSize()
            .imePadding()
            .background(Color.Black.copy(alpha = 0.62f * progress))
            .clickable(onClick = {}),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .padding(top = 8.dp)
                .width(520.dp)
                .heightIn(max = 220.dp)
                .graphicsLayer {
                    alpha = progress
                    scaleX = 0.97f + 0.03f * progress
                    scaleY = 0.97f + 0.03f * progress
                }
                .clip(LumaShapes.sheet)
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.OutlineStrong, LumaShapes.sheet)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "跳转路径",
                style = LumaType.titleL.copy(fontSize = 18.sp),
                color = LumaColors.Text,
            )
            Text(
                "支持绝对路径、UNC 共享和相对路径；回车前往，返回键关闭。",
                style = LumaType.caption,
                color = LumaColors.Tertiary,
            )
            Spacer(Modifier.height(2.dp))
            OutlinedTextField(
                value = ui.pathDraft,
                onValueChange = { ui.pathDraft = it },
                singleLine = true,
                label = { Text("远端路径") },
                textStyle = LumaType.bodyM,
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
                    label = "前往",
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

/* -------------------------------------------------------------- top panel */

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
                    colors = listOf(
                        LumaColors.Accent.copy(alpha = 0.13f),
                        Color.Transparent,
                    ),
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
                            if (transfer.kind == TransferKind.UPLOAD) {
                                Icons.Outlined.Upload
                            } else {
                                Icons.Outlined.Download
                            },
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

/* ---------------------------------------------------------------- helpers */

private fun detailActionLabel(
    action: FilesDetailAction,
    selected: FileEntry?,
    marked: Boolean,
): String = when (action) {
    FilesDetailAction.OPEN -> "打开此文件夹"
    FilesDetailAction.DOWNLOAD -> when {
        selected?.isDirectory == true -> "下载整个文件夹"
        else -> "下载到本机"
    }

    FilesDetailAction.MARK -> if (marked) "取消多选" else "标记多选"
    FilesDetailAction.UPLOAD -> "上传到当前目录"
}

private fun fileExtension(entry: FileEntry): String =
    entry.name.substringAfterLast('.', "").uppercase(Locale.US).ifBlank { "未知" }

private fun fileMeta(entry: FileEntry): String =
    if (entry.isDirectory) "文件夹" else "${fileExtension(entry)} 文件"

private fun parentLabel(path: String): String {
    val trimmed = path.trimEnd('\\', '/')
    val separator = if ('\\' in trimmed) '\\' else '/'
    val parent = trimmed.substringBeforeLast(separator, "")
    return if (parent.isBlank() || parent == trimmed) trimmed else parent
}

private fun transferStateFor(transfer: ActiveTransfer?, selected: FileEntry?): String = when {
    transfer == null -> "未开始"
    selected == null -> statusLabel(transfer)
    transfer.name == selected.name -> statusLabel(transfer)
    else -> "未开始"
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
