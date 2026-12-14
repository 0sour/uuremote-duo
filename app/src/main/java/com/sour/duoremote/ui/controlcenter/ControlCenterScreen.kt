package com.sour.duoremote.ui.controlcenter

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.ui.components.BannerTone
import com.sour.duoremote.ui.components.DuoAction
import com.sour.duoremote.ui.components.DuoActionButton
import com.sour.duoremote.ui.components.DuoBanner
import com.sour.duoremote.ui.components.DuoPageHeader
import com.sour.duoremote.ui.components.DuoTabBar
import com.sour.duoremote.ui.components.gamepadFocusRing
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.lumaPageEnter
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.luma.LumaValueText
import com.sour.duoremote.ui.shell.DuoConfirmPanel
import com.sour.duoremote.ui.shell.DuoOverlay
import com.sour.duoremote.ui.shell.rememberOverlayInitialFocus
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors

/**
 * In-stream control center. The top host keeps the video; this pane owns the bottom panel in
 * dual mode and the whole frame in single mode. Playback changes stay pending until "应用并重连".
 */
@Composable
fun ControlCenterScreen(
    state: ControlCenterState,
    settings: DuoSettings,
    member: MemberState,
    paywallOpen: Boolean,
    onAdjust: (ControlField, Int) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    onOpenHelp: () -> Unit,
    onDismissPaywall: () -> Unit,
    onOpenMembership: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val pending = state.pendingCount(settings)
    val subTabs = state.subTabCount()
    val contentKey = state.group.ordinal * 10 + state.subTab
    val freeNotice = state.group == ControlGroup.PICTURE &&
        state.subTab == 0 &&
        member.known &&
        !member.isVip
    BackHandler(onBack = onClose)

    BoxWithConstraints(modifier.fillMaxSize().background(colors.bg).lumaPageEnter()) {
        val wide = maxWidth >= 700.dp
        Column(Modifier.fillMaxSize()) {
            DuoPageHeader(
                title = "控制中心",
                subtitle = "${state.group.label} · ${state.group.hint}",
                onBack = onClose,
                trailing = if (pending > 0) "$pending 项待应用" else "改动即时保存",
                badge = { if (member.known) MemberBadge(member) },
                compact = !wide,
            )
            if (wide) {
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GroupRail(
                        state = state,
                        onGroup = { state.moveGroup(it - state.group.ordinal) },
                        onSubTab = { state.moveSubTab(it - state.subTab) },
                    )
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        ContentHeader(state.group, state.subTab, pending)
                        if (freeNotice) {
                            DuoBanner(
                                "免费版按 30 帧 / 高清 / 自动码率连接；升级后可调高",
                                tone = BannerTone.Warning,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                        AnimatedControlList(
                            contentKey = contentKey,
                            state = state,
                            settings = settings,
                            member = member,
                            onSelect = state::selectRow,
                            onAdjust = onAdjust,
                            onOpenHelp = onOpenHelp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                DuoTabBar(
                    items = ControlGroup.entries.map { it.label },
                    selectedIndex = state.group.ordinal,
                    onSelect = { state.moveGroup(it - state.group.ordinal) },
                    compact = true,
                )
                if (subTabs > 0) {
                    DuoTabBar(
                        items = subTabsFor(state.group),
                        selectedIndex = state.subTab,
                        onSelect = { state.moveSubTab(it - state.subTab) },
                        compact = true,
                    )
                }
                if (freeNotice) {
                    DuoBanner(
                        "免费版按 30 帧 / 高清 / 自动码率连接；升级后可调高",
                        tone = BannerTone.Warning,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                AnimatedControlList(
                    contentKey = contentKey,
                    state = state,
                    settings = settings,
                    member = member,
                    onSelect = state::selectRow,
                    onAdjust = onAdjust,
                    onOpenHelp = onOpenHelp,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                )
            }
            ApplyBar(
                pending = pending,
                onCancel = onCancel,
                onApply = onApply,
                onClose = onClose,
                wide = wide,
            )
            FooterHint(pending)
        }
        if (paywallOpen) {
            val cancelFocus = rememberOverlayInitialFocus()
            DuoOverlay(
                onDismiss = onDismissPaywall,
                onPanelKey = { event ->
                    if (event.key == Key.ButtonA ||
                        event.key == Key.ButtonB ||
                        event.key == Key.Back
                    ) {
                        onDismissPaywall()
                        true
                    } else {
                        false
                    }
                },
            ) {
                DuoConfirmPanel(
                    title = "会员专属画质",
                    body = "免费版按 30 帧 / 高清 / 自动码率连接。VIP 解锁 144 帧、原画与最高 500Mbps；SVIP 另含全球节点。",
                    confirmLabel = "查看会员权益",
                    cancelLabel = "暂不",
                    danger = false,
                    accent = true,
                    cancelFocus = cancelFocus,
                    onCancel = onDismissPaywall,
                    onConfirm = onOpenMembership,
                )
            }
        }
    }
}

@Composable
private fun GroupRail(
    state: ControlCenterState,
    onGroup: (Int) -> Unit,
    onSubTab: (Int) -> Unit,
) {
    val colors = LocalDuoColors.current
    Column(
        Modifier
            .width(176.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(DuoRadius.lg))
            .background(colors.surface1)
            .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.lg))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ControlGroup.entries.forEach { item ->
            val selected = item == state.group
            val background by animateColorAsState(
                targetValue = if (selected) colors.accentSoft else Color.Transparent,
                animationSpec = tween(LumaMotion.Select),
                label = "group-bg",
            )
            val foreground by animateColorAsState(
                targetValue = if (selected) colors.accent else colors.textSecondary,
                animationSpec = tween(LumaMotion.Select),
                label = "group-fg",
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(DuoRadius.sm))
                    .background(background)
                    .clickable { onGroup(item.ordinal) }
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (selected) colors.accent else Color.Transparent),
                )
                Text(
                    item.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = foreground,
                )
            }
        }
        if (state.subTabCount() > 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .padding(horizontal = 6.dp)
                    .background(colors.outline.copy(alpha = 0.6f)),
            )
            subTabsFor(state.group).forEachIndexed { index, label ->
                val selected = index == state.subTab
                val subBackground by animateColorAsState(
                    targetValue = if (selected) colors.accentSoft else Color.Transparent,
                    animationSpec = tween(LumaMotion.Select),
                    label = "subtab-bg",
                )
                val subForeground by animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.textTertiary,
                    animationSpec = tween(LumaMotion.Select),
                    label = "subtab-fg",
                )
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = subForeground,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(DuoRadius.sm))
                        .background(subBackground)
                        .clickable { onSubTab(index) }
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "上屏保持视频",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

private fun subTabsFor(group: ControlGroup): List<String> = when (group) {
    ControlGroup.PICTURE -> listOf("画面", "显示")
    ControlGroup.PERIPHERAL -> listOf("手柄", "触摸板与键盘", "声音")
    ControlGroup.SECURITY, ControlGroup.MORE -> emptyList()
}

@Composable
private fun ContentHeader(group: ControlGroup, subTab: Int, pending: Int) {
    val colors = LocalDuoColors.current
    val sub = subTabsFor(group).getOrNull(subTab)
    Row(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (sub != null) "${group.label} · $sub" else group.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (pending > 0) "应用后重连" else "已保存",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = if (pending > 0) colors.warning else colors.textTertiary,
        )
    }
}

@Composable
private fun AnimatedControlList(
    contentKey: Int,
    state: ControlCenterState,
    settings: DuoSettings,
    member: MemberState,
    onSelect: (Int) -> Unit,
    onAdjust: (ControlField, Int) -> Unit,
    onOpenHelp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LumaTabTransition(
        index = contentKey,
        modifier = modifier,
    ) { key ->
        val group = ControlGroup.entries[
            (key / 10).coerceIn(0, ControlGroup.entries.lastIndex)
        ]
        val subTab = key % 10
        val tabRows = controlRows(group, subTab, state.draft, settings, member)
        // One scroll state per page instance: AnimatedContent keeps the outgoing list
        // composed for a few frames, and a shared LazyListState cannot back both.
        val listState = rememberLazyListState()
        LaunchedEffect(state.rowIndex) {
            if (tabRows.isNotEmpty()) {
                runCatching {
                    listState.animateScrollToItem(
                        state.rowIndex.coerceIn(0, tabRows.lastIndex),
                    )
                }
            }
        }
        ControlList(
            rows = tabRows,
            selectedIndex = if (key == contentKey) state.rowIndex else -1,
            listState = listState,
            onSelect = onSelect,
            onAdjust = onAdjust,
            onOpenHelp = onOpenHelp,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun ControlList(
    rows: List<ControlRow>,
    selectedIndex: Int,
    listState: LazyListState,
    onSelect: (Int) -> Unit,
    onAdjust: (ControlField, Int) -> Unit,
    onOpenHelp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(rows) { index, row ->
            ControlRowView(
                row = row,
                selected = index == selectedIndex,
                onClick = {
                    onSelect(index)
                    val field = row.field ?: return@ControlRowView
                    if (!row.enabled) return@ControlRowView
                    if (field == ControlField.GUIDE) onOpenHelp() else onAdjust(field, 1)
                },
            )
        }
    }
}

@Composable
private fun MemberBadge(member: MemberState) {
    val tone = if (member.isVip) LumaColors.Vip else LumaColors.Accent
    Text(
        member.label,
        style = LumaType.micro,
        color = tone,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tone.copy(alpha = 0.10f))
            .border(1.dp, tone.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun ControlRowView(
    row: ControlRow,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val background by animateColorAsState(
        targetValue = when {
            !row.enabled -> LumaColors.Surface1.copy(alpha = 0.55f)
            selected -> LumaColors.Surface3
            else -> LumaColors.Surface1
        },
        animationSpec = tween(LumaMotion.Select),
        label = "control-bg",
    )
    val outline by animateColorAsState(
        targetValue = when {
            row.danger -> LumaColors.Error.copy(alpha = 0.45f)
            selected -> LumaColors.FocusRing.copy(alpha = 0.5f)
            else -> LumaColors.Outline
        },
        animationSpec = tween(LumaMotion.Select),
        label = "control-outline",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .gamepadFocusRing(selected, 10.dp)
            .clip(shape)
            .background(background)
            .border(
                1.dp,
                outline,
                shape,
            )
            .clickable(enabled = row.enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.title,
                    style = LumaType.bodyL.copy(fontWeight = FontWeight.SemiBold),
                    color = when {
                        row.danger -> LumaColors.Error
                        !row.enabled -> LumaColors.Tertiary
                        else -> LumaColors.Text
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (row.pending) {
                    RowTag("待应用", LumaColors.Warning)
                }
                if (row.requiresReconnect) {
                    RowTag("重连", LumaColors.Tertiary)
                }
                if (row.locked) {
                    RowTag(row.lockLabel ?: "VIP", LumaColors.Vip)
                } else if (row.paid) {
                    RowTag("VIP", LumaColors.Vip)
                }
                if (row.tag != null) {
                    RowTag(row.tag, LumaColors.Tertiary)
                }
            }
            Text(
                row.description,
                style = LumaType.caption,
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        LumaValueText(
            value = row.value,
            style = LumaType.bodyL.copy(fontWeight = FontWeight.Medium),
            color = when {
                row.danger -> LumaColors.Error
                !row.enabled -> LumaColors.Tertiary
                else -> LumaColors.Accent
            },
        )
    }
}

@Composable
private fun RowTag(text: String, tone: Color) {
    Text(
        text,
        style = LumaType.micro,
        color = tone,
        modifier = Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(tone.copy(alpha = 0.10f))
            .border(1.dp, tone.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
private fun ApplyBar(
    pending: Int,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    onClose: () -> Unit,
    wide: Boolean,
) {
    val colors = LocalDuoColors.current
    val barHeight by animateDpAsState(
        targetValue = if (pending > 0) 76.dp else 44.dp,
        animationSpec = tween(LumaMotion.Select),
        label = "apply-bar-height",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(barHeight)
            .padding(horizontal = if (wide) 14.dp else 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (pending > 0) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DuoBanner(
                    "画面设置改动，应用后会重连视频",
                    tone = BannerTone.Warning,
                    trailing = "$pending 项",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DuoActionButton(
                        DuoAction("取消修改"),
                        selected = false,
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        height = 32,
                    )
                    DuoActionButton(
                        DuoAction("应用并重连", primary = true),
                        selected = false,
                        onClick = onApply,
                        modifier = Modifier.weight(1f),
                        height = 32,
                    )
                }
            }
        } else {
            Text(
                "缩放、外设与安全选项即时生效",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textTertiary,
                modifier = Modifier.weight(1f),
            )
            DuoActionButton(
                DuoAction("完成"),
                selected = false,
                onClick = onClose,
                height = 32,
            )
        }
    }
}

@Composable
private fun FooterHint(pending: Int) {
    val colors = LocalDuoColors.current
    val keys = LocalDuoKeys.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text("L1/R1 分组", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.textTertiary)
        Text("L2/R2 子页", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.textTertiary)
        Text("←→ 调整", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.textTertiary)
        Text("${keys.confirm} 选择", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.textTertiary)
        Spacer(Modifier.weight(1f))
        if (pending > 0) {
            Text(
                "${keys.secondary} 应用 · ${keys.action} 取消 · ${keys.back} 关闭",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.warning,
            )
        } else {
            Text(
                "${keys.back} 关闭",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textTertiary,
            )
        }
    }
}
