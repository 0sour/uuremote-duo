package com.sour.duoremote.ui.files

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.R
import com.sour.duoremote.session.QueueTaskStatus
import com.sour.duoremote.session.TransferDirection
import com.sour.duoremote.session.TransferHistoryItem
import com.sour.duoremote.session.TransferHistoryStatus
import com.sour.duoremote.session.TransferTask
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.lumaPageEnter
import com.sour.duoremote.ui.luma.LumaShapes

private data class TopCopy(
    val eyebrow: String,
    val title: String,
    val sub: String,
    val art: ImageVector,
)

/** Read-only top-panel flow overview; reacts to the same state objects as the bottom flow. */
@Composable
fun FileTransferTopOverview(
    filesUi: FilesUiState,
    localFilesUi: LocalFilesUiState,
    tasks: List<TransferTask>,
    history: List<TransferHistoryItem>,
    remotePath: String,
    deviceName: String,
    modifier: Modifier = Modifier,
) {
    val active = tasks.firstOrNull { it.status == QueueTaskStatus.ACTIVE }
    val waiting = tasks.count { it.status == QueueTaskStatus.WAITING }
    val screen = filesUi.screen
    val localPath = localFilesUi.current?.path.orEmpty()
    val localVolume = localFilesUi.volumes.firstOrNull { it.id == localFilesUi.current?.volumeId }
        ?: localFilesUi.volumes.firstOrNull()
    val volumeLabel = localVolume?.label ?: localFilesUi.current?.label ?: "本机存储"
    val remotePicks = filesUi.remotePicks
    val localPicks = filesUi.localPicks
    val pending = filesUi.pendingTransfer?.items.orEmpty()
    val copy = when (screen) {
        FilesScreenPage.HOME -> TopCopy(
            eyebrow = "文件传输",
            title = "文件传输",
            sub = "从上屏查看流程与进度，在下屏选择操作",
            art = Icons.Outlined.Download,
        )

        FilesScreenPage.QUEUE -> when {
            filesUi.queueTab == FilesQueueTab.HISTORY -> TopCopy(
                eyebrow = "FILE TRANSFER",
                title = "最近传输",
                sub = "完成、失败与取消的任务记录在下屏查看",
                art = Icons.Outlined.History,
            )

            active != null -> TopCopy(
                eyebrow = "FILE TRANSFER · QUEUE",
                title = "正在传输",
                sub = "下屏管理队列、取消任务或查看历史",
                art = Icons.Outlined.Queue,
            )

            else -> TopCopy(
                eyebrow = "FILE TRANSFER · QUEUE",
                title = "队列为空",
                sub = "下屏从远程下载或从本地上传开始新的任务",
                art = Icons.Outlined.Queue,
            )
        }

        FilesScreenPage.DOWNLOAD_REMOTE -> TopCopy(
            eyebrow = "从远程下载 · 步骤 1 / 2",
            title = "选择远程文件",
            sub = "当前目录 $remotePath",
            art = Icons.Outlined.Download,
        )

        FilesScreenPage.DOWNLOAD_LOCAL -> TopCopy(
            eyebrow = "从远程下载 · 步骤 2 / 2",
            title = "选择保存位置",
            sub = "$volumeLabel · $localPath",
            art = Icons.Outlined.Folder,
        )

        FilesScreenPage.UPLOAD_LOCAL -> TopCopy(
            eyebrow = "从本地上传 · 步骤 1 / 2",
            title = "选择本机文件",
            sub = "$volumeLabel · $localPath",
            art = Icons.Outlined.Upload,
        )

        FilesScreenPage.UPLOAD_REMOTE -> TopCopy(
            eyebrow = "从本地上传 · 步骤 2 / 2",
            title = "选择电脑目录",
            sub = "目标目录 $remotePath",
            art = Icons.Outlined.Upload,
        )
    }
    val accentColor = LumaColors.Accent
    val stageColor = LumaColors.Bg
    val textColor = LumaColors.Text
    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(
            color = textColor,
            fontSize = 10.sp,
        ),
    ) {
    Box(
        modifier
            .fillMaxSize()
            .background(stageColor),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.13f), Color.Transparent),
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
                .padding(start = 30.dp, end = 30.dp, top = 24.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.5.dp))
                        .background(LumaColors.Surface1)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(5.5.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_brand_icon),
                        contentDescription = "DuoRemote",
                        modifier = Modifier.size(15.dp).clip(RoundedCornerShape(3.dp)),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    "DuoRemote",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = LumaColors.Text,
                    letterSpacing = 0.1.sp,
                )
                Spacer(Modifier.width(5.dp))
                Text("· 文件", fontSize = 8.sp, color = LumaColors.Tertiary)
                Spacer(Modifier.weight(1f))
                Text(
                    "READ ONLY",
                    fontSize = 7.5.sp,
                    letterSpacing = 1.8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LumaColors.Tertiary,
                )
            }
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).lumaPageEnter(screen)) {
                    Text(
                        copy.eyebrow,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Medium,
                        color = LumaColors.Accent,
                    )
                    Text(
                        copy.title,
                        fontSize = 33.sp,
                        lineHeight = 35.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                        color = LumaColors.Text,
                        modifier = Modifier.padding(top = 5.dp, bottom = 4.dp),
                    )
                    Text(
                        copy.sub,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = LumaColors.Secondary,
                        modifier = Modifier.padding(bottom = 12.dp).widthIn(max = 380.dp),
                    )
                    Column(
                        Modifier.widthIn(max = 395.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        when (screen) {
                            FilesScreenPage.HOME -> {
                                TopFeatureCard(
                                    left = "开始",
                                    right = "下屏操作",
                                    features = listOf(
                                        Icons.Outlined.Queue to "传输队列 / 历史 · 多任务顺序执行",
                                        Icons.Outlined.Download to "从远程下载 · 远程选文件 → 本机选位置",
                                        Icons.Outlined.Upload to "从本地上传 · 本机选文件 → 远程选目录",
                                    ),
                                )
                                active?.let { task ->
                                    TopProgressCard(
                                        label = (if (task.direction == TransferDirection.UPLOAD) "上传中" else "下载中") + " · 当前任务",
                                        name = task.name,
                                        target = (if (task.direction == TransferDirection.UPLOAD) "上传到 " else "保存到 ") +
                                            task.targetPath,
                                        progress = task.progress,
                                    )
                                }
                            }

                            FilesScreenPage.QUEUE -> {
                                when {
                                    filesUi.queueTab == FilesQueueTab.HISTORY -> {
                                        val completed = history.count { it.status == TransferHistoryStatus.COMPLETED }
                                        val failed = history.count { it.status != TransferHistoryStatus.COMPLETED }
                                        TopFeatureCard(
                                            left = "历史记录",
                                            right = "最近 ${history.size} 条",
                                            features = listOf(
                                                Icons.Outlined.Check to "已完成 · $completed",
                                                Icons.Outlined.WarningAmber to "失败 / 取消 · $failed",
                                            ),
                                        )
                                    }

                                    active != null -> {
                                        TopProgressCard(
                                            label = if (active.direction == TransferDirection.UPLOAD) "上传中" else "下载中",
                                            name = active.name,
                                            target = (if (active.direction == TransferDirection.UPLOAD) "上传到 " else "保存到 ") +
                                                active.targetPath,
                                            progress = active.progress,
                                        )
                                        TopFeatureCard(
                                            left = "队列",
                                            right = "${tasks.size} 项",
                                            features = listOf(
                                                Icons.Outlined.Schedule to "等待中 · $waiting 项",
                                            ),
                                        )
                                    }
                                }
                            }

                            FilesScreenPage.DOWNLOAD_REMOTE -> {
                                TopSummaryCard(
                                    left = "已选文件",
                                    right = "${remotePicks.size} 项",
                                    value = if (remotePicks.isEmpty()) {
                                        "尚未选择"
                                    } else {
                                        formatTransferSize(remotePicks.sumOf { it.size.coerceAtLeast(0L) })
                                    },
                                    paths = listOf("下一步：在下屏选择本机保存位置"),
                                )
                            }

                            FilesScreenPage.DOWNLOAD_LOCAL -> {
                                TopSummaryCard(
                                    left = "待下载",
                                    right = "${pending.size} 项 · ${formatTransferSize(pending.sumOf { it.size.coerceAtLeast(0L) })}",
                                    value = null,
                                    paths = listOf(localPath, "确认后将在下屏加入传输队列"),
                                )
                            }

                            FilesScreenPage.UPLOAD_LOCAL -> {
                                TopSummaryCard(
                                    left = "已选文件",
                                    right = "${localPicks.size} 项",
                                    value = if (localPicks.isEmpty()) {
                                        "尚未选择"
                                    } else {
                                        formatTransferSize(localPicks.sumOf { it.size.coerceAtLeast(0L) })
                                    },
                                    paths = listOf("下一步：在下屏选择电脑目标目录"),
                                )
                            }

                            FilesScreenPage.UPLOAD_REMOTE -> {
                                TopSummaryCard(
                                    left = "待上传",
                                    right = "${pending.size} 项 · ${formatTransferSize(pending.sumOf { it.size.coerceAtLeast(0L) })}",
                                    value = null,
                                    paths = listOf(remotePath, "确认后将在下屏加入传输队列"),
                                )
                            }
                        }
                    }
                    if (screen == FilesScreenPage.HOME || screen == FilesScreenPage.QUEUE) {
                        Row(
                            Modifier.padding(top = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            TopChip("队列", tasks.size.toString())
                            TopChip("历史", history.size.toString())
                        }
                    }
                }
                Spacer(Modifier.width(20.dp))
                Box(
                    Modifier
                        .size(130.dp)
                        .lumaPageEnter(screen)
                        .clip(RoundedCornerShape(17.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(LumaColors.Surface2, LumaColors.Surface1),
                                start = Offset(0f, 0f),
                                end = Offset(500f, 500f),
                            ),
                        )
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(17.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        copy.art,
                        contentDescription = null,
                        tint = LumaColors.Accent,
                        modifier = Modifier.size(59.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("上屏只读 · 操作全部在下屏", fontSize = 8.sp, color = LumaColors.Tertiary)
                Text("$deviceName · 已连接", fontSize = 8.sp, color = LumaColors.Tertiary)
            }
        }
    }
    }
}

@Composable
private fun TopCardBox(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(9.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        content()
    }
}

@Composable
private fun TopCardHeader(left: String, right: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(left, fontSize = 7.5.sp, letterSpacing = 0.5.sp, color = LumaColors.Tertiary)
        Spacer(Modifier.weight(1f))
        Text(right, fontSize = 7.5.sp, color = LumaColors.Tertiary, maxLines = 1)
    }
}

@Composable
private fun TopFeatureCard(
    left: String,
    right: String,
    features: List<Pair<ImageVector, String>>,
) {
    TopCardBox {
        TopCardHeader(left, right)
        features.forEach { (icon, text) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(LumaColors.Surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = LumaColors.Accent, modifier = Modifier.size(10.dp))
                }
                Spacer(Modifier.width(7.dp))
                Text(text, fontSize = 10.sp, color = LumaColors.Secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TopProgressCard(
    label: String,
    name: String,
    target: String,
    progress: Float,
) {
    val pct = (progress * 100f).toInt().coerceIn(0, 100)
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(300),
        label = "top-progress",
    )
    TopCardBox {
        TopCardHeader(label, "$pct%")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = LumaColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "$pct%",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = LumaColors.Accent,
            )
        }
        Text(
            target,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = LumaColors.Secondary,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(LumaColors.Surface4),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(LumaColors.Accent),
            )
        }
    }
}

@Composable
private fun TopSummaryCard(
    left: String,
    right: String,
    value: String?,
    paths: List<String>,
) {
    TopCardBox {
        TopCardHeader(left, right)
        if (value != null) {
            Text(value, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = LumaColors.Text)
        }
        paths.forEachIndexed { index, path ->
            Text(
                path,
                fontSize = if (index == 0 && value == null) 11.sp else 9.5.sp,
                lineHeight = if (index == 0 && value == null) 14.sp else 12.sp,
                fontFamily = FontFamily.Monospace,
                color = LumaColors.Secondary,
                modifier = if (value == null && index == 0) Modifier.padding(bottom = 1.dp) else Modifier,
            )
        }
    }
}

@Composable
private fun TopChip(label: String, value: String) {
    Row(
        Modifier
            .height(21.dp)
            .clip(RoundedCornerShape(50))
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(50))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 8.5.sp, color = LumaColors.Secondary)
        Spacer(Modifier.width(4.dp))
        Text(
            value,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = LumaColors.Text,
        )
    }
}
