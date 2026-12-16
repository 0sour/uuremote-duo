// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.screens.keysetup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.BuildConfig
import com.sour.duoremote.ui.files.LocalEntry
import com.sour.duoremote.ui.files.LocalVolume
import com.sour.duoremote.ui.files.LocalVolumeKind
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.components.DuoPressable
import com.sour.duoremote.ui.home.DuoBrandMark
import com.sour.duoremote.ui.luma.DuoKeys
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.lumaPageEnter
import com.sour.duoremote.ui.theme.DuoColors
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class KeyTone { NEUTRAL, ACCENT, OK, WARN, ERROR }

private data class TopSpec(
    val eyebrow: String,
    val title: String,
    val description: String,
    val status: String,
    val tone: KeyTone,
    val chips: List<Pair<String, KeyTone>>,
    val cardEyebrow: String,
    val fileName: String,
    val fileMeta: String,
    val note: String,
    val cardIcon: ImageVector,
    val cardTone: KeyTone,
    val progress: Boolean = false,
)

private fun TopSpec(controller: KeySetupController, page: KeySetupController.Page = controller.page): TopSpec {
    val selected = controller.selected
    val pickedName = selected?.name ?: "尚未选择 APK"
    return when (page) {
        KeySetupController.Page.PERMISSION -> TopSpec(
            eyebrow = "首次使用 · 准备文件访问",
            title = "先在双屏应用内\n选择官方 TV APK",
            description = "Android 系统文件选择器是独立单屏页面；DuoRemote 改用应用内的双屏文件浏览，上屏只读、下屏操作。",
            status = "需要存储权限",
            tone = KeyTone.WARN,
            chips = listOf(
                "等待存储授权" to KeyTone.WARN,
                "不上传" to KeyTone.NEUTRAL,
                "不执行 APK" to KeyTone.NEUTRAL,
            ),
            cardEyebrow = "等待授权",
            fileName = "尚未选择 APK",
            fileMeta = "授权后可浏览 Download",
            note = "授权仅用于在本机定位官方 TV 3.5.0 APK；系统授权页无法双屏，返回后所有选择步骤都在双屏内完成。",
            cardIcon = Icons.AutoMirrored.Outlined.InsertDriveFile,
            cardTone = KeyTone.NEUTRAL,
        )

        KeySetupController.Page.SETUP -> TopSpec(
            eyebrow = "首次使用 · 导入签名材料",
            title = "先导入官方\nUU 远程 TV 3.5.0 APK",
            description = "应用只在本机读取 APK 内的 classes*.dex，通过 SHA-256 定位 24 字节签名材料，加密保存后立即删除临时文件。",
            status = "等待选择文件",
            tone = KeyTone.ACCENT,
            chips = listOf(
                "存储已授权" to KeyTone.OK,
                "本机处理" to KeyTone.NEUTRAL,
                "不上传" to KeyTone.NEUTRAL,
            ),
            cardEyebrow = "待导入文件",
            fileName = "尚未选择 APK",
            fileMeta = "点击下屏“选择官方 TV APK”",
            note = "上屏只展示说明与当前文件信息；授权、浏览、选择与确认全部在下屏完成。",
            cardIcon = Icons.AutoMirrored.Outlined.InsertDriveFile,
            cardTone = KeyTone.NEUTRAL,
        )

        KeySetupController.Page.PICKER -> {
            val bad = selected?.let { looksLikeAndroid446(it.name) } == true
            TopSpec(
                eyebrow = "首次使用 · 选择 APK",
                title = "在应用内浏览\n官方 TV 3.5.0 APK",
                description = "左侧选择存储位置，中间浏览 .apk；按确认或方向键右直接跳到右侧的导入与返回操作。",
                status = "正在选择文件",
                tone = KeyTone.ACCENT,
                chips = listOf(
                    "应用内双屏浏览" to KeyTone.OK,
                    "仅显示 APK" to KeyTone.NEUTRAL,
                ),
                cardEyebrow = if (selected != null) "当前选中" else "当前预览",
                fileName = selected?.name ?: "尚未选择文件",
                fileMeta = if (selected != null) {
                    "${formatKeySize(selected.size)} · 待校验"
                } else {
                    "下屏点击 APK 行以选中"
                },
                note = if (bad) {
                    "这是 Android 4.46 安装包，不含所需签名材料；请改选 TV 3.5.0。"
                } else {
                    "官方 Android 4.46 APK 不含所需 24 字节签名材料，导入后会提示无法提取。"
                },
                cardIcon = Icons.AutoMirrored.Outlined.InsertDriveFile,
                cardTone = when {
                    selected == null -> KeyTone.NEUTRAL
                    bad -> KeyTone.ERROR
                    else -> KeyTone.OK
                },
            )
        }

        KeySetupController.Page.VERIFYING -> TopSpec(
            eyebrow = "首次使用 · 校验 APK",
            title = "正在本机读取\nclasses*.dex",
            description = "在 APK 的 DEX 中定位签名材料并核对指纹；此过程完全在本机进行，不上传文件内容。",
            status = "正在校验",
            tone = KeyTone.ACCENT,
            chips = listOf(
                "本机解析" to KeyTone.NEUTRAL,
                "SHA-256 校验" to KeyTone.NEUTRAL,
            ),
            cardEyebrow = "校验进行中",
            fileName = pickedName,
            fileMeta = "正在读取 DEX 并匹配指纹…",
            note = "完成后临时文件会被立即删除。",
            cardIcon = Icons.Outlined.Security,
            cardTone = KeyTone.WARN,
            progress = true,
        )

        KeySetupController.Page.READY -> TopSpec(
            eyebrow = "首次使用 · 导入完成",
            title = "签名材料已就绪",
            description = "24 字节签名材料已加密保存在本机安全存储，临时 APK 已删除。现在可以进入登录页。",
            status = "材料已保存",
            tone = KeyTone.OK,
            chips = listOf(
                "指纹校验通过" to KeyTone.OK,
                "已加密保存" to KeyTone.OK,
                "不上传" to KeyTone.NEUTRAL,
            ),
            cardEyebrow = "已导入文件",
            fileName = pickedName,
            fileMeta = "指纹 ${controller.fingerprintPrefix ?: BuildConfig.UU_KEY_FINGERPRINT.take(8)}… · 24 B · 本机加密",
            note = "退出登录不会清除签名材料；设置 → 安全中可重新导入或清除。",
            cardIcon = Icons.Outlined.Check,
            cardTone = KeyTone.OK,
        )

        KeySetupController.Page.ERROR -> TopSpec(
            eyebrow = "首次使用 · 导入失败",
            title = "无法提取\n有效签名材料",
            description = "该 APK 不包含官方 TV 3.5.0 的签名材料，或文件已损坏。请重新选择官方 TV 3.5.0 安装包。",
            status = "校验未通过",
            tone = KeyTone.ERROR,
            chips = listOf(
                "校验未通过" to KeyTone.ERROR,
                "请使用 TV 3.5.0" to KeyTone.NEUTRAL,
            ),
            cardEyebrow = "所选文件",
            fileName = pickedName,
            fileMeta = controller.errorMessage ?: "缺少签名材料",
            note = "官方 Android 4.46 APK 不含该材料，必须使用 TV 3.5.0。",
            cardIcon = Icons.Outlined.WarningAmber,
            cardTone = KeyTone.ERROR,
        )
    }
}

@Composable
fun KeySetupTopPane(controller: KeySetupController) {
    val colors = LocalDuoColors.current
    val spec = TopSpec(controller)
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DuoBrandMark()
            Spacer(Modifier.width(9.dp))
            Text(
                "DuoRemote",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                ),
                color = colors.textPrimary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "非官方",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.pill))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            val statusDot by animateColorAsState(
                targetValue = toneColor(spec.tone, colors),
                animationSpec = tween(LumaMotion.Select),
                label = "keysetup-top-dot",
            )
            Box(
                Modifier
                    .size(6.dp)
                    .background(statusDot, RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                spec.status,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = colors.textTertiary,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "READ ONLY",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.accent.copy(alpha = 0.55f),
            )
        }

        AnimatedContent(
            targetState = controller.page,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                (
                    fadeIn(tween(LumaMotion.TabIn)) +
                        slideInVertically(tween(LumaMotion.TabIn)) { it / 24 }
                    ).togetherWith(
                    fadeOut(tween(LumaMotion.PageOut)),
                ).using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.Center,
            label = "keysetup-top-page",
        ) { currentPage ->
            val pageSpec = TopSpec(controller, currentPage)
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1.05f)) {
                    Text(
                        spec.eyebrow,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.accent,
                    )
                    Text(
                        spec.title,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 30.sp,
                            lineHeight = 35.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.textPrimary,
                        modifier = Modifier.padding(top = 7.dp),
                    )
                    Text(
                        spec.description,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                        ),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Column(
                        modifier = Modifier.padding(top = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StepRow(1, "选择官方 TV 3.5.0 APK", "必须使用 TV 3.5.0 安装包；官方 Android 4.46 APK 不含所需材料。")
                        StepRow(2, "本机解析与指纹校验", "读取 classes*.dex，按 SHA-256 指纹匹配签名材料。")
                        StepRow(3, "加密保存，不上传、不执行", "材料仅保存在本机安全存储；不会安装或运行所选 APK。")
                    }
                    Row(
                        modifier = Modifier.padding(top = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        spec.chips.forEach { (text, tone) -> KeyChip(text, tone) }
                    }
                }
    
                TopPreviewCard(controller, spec, colors, Modifier.width(272.dp))
            }
    
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "上屏只读 · 操作在下屏完成",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textTertiary,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontFamily = MaterialTheme.typography.bodySmall.fontFamily,
                ),
                color = colors.textTertiary.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun StepRow(number: Int, title: String, detail: String) {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DuoRadius.lg))
            .background(colors.surface1.copy(alpha = 0.72f))
            .border(1.dp, colors.outline.copy(alpha = 0.55f), RoundedCornerShape(DuoRadius.lg))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.accent,
            )
        }
        Column {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
            )
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                ),
                color = colors.textTertiary,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

@Composable
private fun TopPreviewCard(
    controller: KeySetupController,
    spec: TopSpec,
    colors: DuoColors,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(DuoRadius.xxl))
            .background(colors.surface1.copy(alpha = 0.94f))
            .border(1.dp, colors.accent.copy(alpha = 0.18f), RoundedCornerShape(DuoRadius.xxl))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    spec.cardIcon,
                    contentDescription = null,
                    tint = toneColor(spec.cardTone, colors),
                    modifier = Modifier.size(13.dp),
                )
            }
            Spacer(Modifier.width(7.dp))
            Text(
                spec.cardEyebrow,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                ),
                color = colors.textTertiary,
            )
        }

        Row(
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(DuoRadius.lg))
                .background(colors.surface3.copy(alpha = 0.35f))
                .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.lg))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(DuoRadius.lg))
                    .background(toneSoft(spec.cardTone, colors)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    spec.cardIcon,
                    contentDescription = null,
                    tint = toneColor(spec.cardTone, colors),
                    modifier = Modifier.size(21.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    spec.fileName,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    spec.fileMeta,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        lineHeight = 12.sp,
                    ),
                    color = colors.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }

        Row(
            Modifier.padding(top = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                TopMeta("目标版本", "TV 3.5.0 · 30500")
                Spacer(Modifier.height(7.dp))
                TopMeta("读取范围", "classes*.dex")
            }
            Column(Modifier.weight(1f)) {
                TopMeta("期望指纹", "${BuildConfig.UU_KEY_FINGERPRINT.take(8)}…")
                Spacer(Modifier.height(7.dp))
                TopMeta("保存方式", "本机加密 · 24 B")
            }
        }

        if (spec.progress) {
            var progress by remember(controller.page) { mutableStateOf(0f) }
            LaunchedEffect(controller.page) { progress = 1f }
            val animated = androidx.compose.animation.core.animateFloatAsState(
                targetValue = progress,
                animationSpec = androidx.compose.animation.core.tween(1300),
                label = "key-verify-progress",
            ).value
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.surface2),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(animated.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(colors.accent),
                )
            }
        }

        Text(
            spec.note,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                lineHeight = 13.sp,
            ),
            color = colors.textTertiary,
            modifier = Modifier.padding(top = 11.dp),
        )
    }
}

@Composable
private fun TopMeta(label: String, value: String) {
    val colors = LocalDuoColors.current
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = colors.textTertiary,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

@Composable
fun KeySetupBottomPane(controller: KeySetupController) {
    val colors = LocalDuoColors.current
    val keys = LocalDuoKeys.current
    val rootFocus = remember { FocusRequester() }
    val page = controller.page

    fun back() {
        when (controller.page) {
            KeySetupController.Page.VERIFYING, KeySetupController.Page.READY -> Unit
            KeySetupController.Page.ERROR -> controller.backToPicker()
            else -> if (!controller.handleBack()) controller.exit()
        }
    }

    LaunchedEffect(controller.page) {
        if (controller.page == KeySetupController.Page.PICKER) {
            withFrameNanos { }
            runCatching { rootFocus.requestFocus() }
        }
    }

    BackHandler { back() }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.bg)
            .lumaPageEnter(key = "keysetup-bottom")
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (controller.page == KeySetupController.Page.PICKER) {
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionUp -> {
                                controller.movePickerFocus(KeySetupController.PickerNav.UP)
                                true
                            }

                            Key.DirectionDown -> {
                                controller.movePickerFocus(KeySetupController.PickerNav.DOWN)
                                true
                            }

                            Key.DirectionLeft -> {
                                controller.movePickerFocus(KeySetupController.PickerNav.LEFT)
                                true
                            }

                            Key.DirectionRight -> {
                                controller.movePickerFocus(KeySetupController.PickerNav.RIGHT)
                                true
                            }

                            Key.ButtonA, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                controller.activatePicker()
                                true
                            }

                            Key.ButtonB, Key.Back, Key.Escape -> {
                                back()
                                true
                            }

                            else -> false
                        }
                    } else if (event.type == KeyEventType.KeyUp) {
                        when (event.key) {
                            Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight,
                            Key.ButtonA, Key.DirectionCenter, Key.Enter, Key.NumPadEnter,
                            Key.ButtonB, Key.Back, Key.Escape,
                            -> true

                            else -> false
                        }
                    } else {
                        false
                    }
                } else if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.ButtonB || event.key == Key.Back || event.key == Key.Escape)
                ) {
                    if (controller.page == KeySetupController.Page.VERIFYING ||
                        controller.page == KeySetupController.Page.READY
                    ) {
                        true
                    } else {
                        back()
                        true
                    }
                } else {
                    false
                }
            },
    ) {
        BottomHeader(controller, keys)
        AnimatedContent(
            targetState = page,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val direction = if (forward) 1 else -1
                (
                    fadeIn(tween(LumaMotion.TabIn)) +
                        slideInHorizontally(tween(LumaMotion.TabIn)) { full ->
                            (full * 0.04f * direction).toInt()
                        }
                    ).togetherWith(
                    fadeOut(tween(LumaMotion.TabOut)) +
                        slideOutHorizontally(tween(LumaMotion.TabOut)) { full ->
                            (full * 0.025f * -direction).toInt()
                        },
                ).using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.TopStart,
            label = "keysetup-page",
        ) { currentPage ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                when (currentPage) {
                    KeySetupController.Page.PERMISSION -> PermissionBottom(controller)
                    KeySetupController.Page.SETUP -> SetupBottom(controller)
                    KeySetupController.Page.PICKER -> PickerBottom(controller)
                    KeySetupController.Page.VERIFYING -> VerifyingBottom(controller)
                    KeySetupController.Page.READY -> ReadyBottom(controller)
                    KeySetupController.Page.ERROR -> ErrorBottom(controller)
                }
            }
        }
        BottomFooter(controller)
    }
}

@Composable
private fun BottomHeader(controller: KeySetupController, keys: DuoKeys.Labels) {
    val colors = LocalDuoColors.current
    val page = controller.page
    val title = when (page) {
        KeySetupController.Page.PERMISSION -> "首次使用 · 准备"
        KeySetupController.Page.SETUP -> "首次使用 · 导入签名材料"
        KeySetupController.Page.PICKER -> "选择官方 TV APK"
        KeySetupController.Page.VERIFYING -> "正在校验 APK"
        KeySetupController.Page.READY -> "导入完成"
        KeySetupController.Page.ERROR -> "导入失败"
    }
    val step = when (page) {
        KeySetupController.Page.PERMISSION -> "步骤 1 / 3"
        KeySetupController.Page.SETUP -> "步骤 2 / 3"
        KeySetupController.Page.PICKER -> "应用内浏览"
        KeySetupController.Page.VERIFYING -> "步骤 3 / 3"
        KeySetupController.Page.READY -> "已完成"
        KeySetupController.Page.ERROR -> "需重新选择"
    }
    val stepTone = when (page) {
        KeySetupController.Page.READY -> KeyTone.OK
        KeySetupController.Page.ERROR -> KeyTone.ERROR
        else -> KeyTone.ACCENT
    }
    val hint = when (page) {
        KeySetupController.Page.PERMISSION -> "${keys.confirm} 确认 · ${keys.back} 退出"
        KeySetupController.Page.SETUP -> "${keys.confirm} 选择 · ${keys.back} 退出"
        KeySetupController.Page.PICKER -> "${keys.confirm} 选择 · ${keys.back} ${if (controller.hasParent) "上一级" else "返回"}"
        KeySetupController.Page.VERIFYING -> "请稍候"
        KeySetupController.Page.READY -> "${keys.confirm} 继续"
        KeySetupController.Page.ERROR -> "${keys.confirm} 重新选择 · ${keys.back} 返回"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DuoBrandMark(size = 20.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.textPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            step,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = toneColor(stepTone, colors),
            modifier = Modifier
                .clip(RoundedCornerShape(DuoRadius.pill))
                .background(toneSoft(stepTone, colors))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Spacer(Modifier.weight(1f))
        Text(
            hint,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = colors.textTertiary,
        )
    }
}

@Composable
private fun BottomFooter(controller: KeySetupController) {
    val colors = LocalDuoColors.current
    val left: String
    val right: String
    when (controller.page) {
        KeySetupController.Page.PERMISSION -> {
            left = "仅读取本机存储"
            right = "权限只用于选择 APK"
        }

        KeySetupController.Page.SETUP -> {
            left = "官方 Android 4.46 APK 不可用"
            right = "非官方客户端"
        }

        KeySetupController.Page.PICKER -> {
            left = if (controller.selected != null) "已选中 1 个文件" else "仅显示文件夹与 .apk 文件"
            right = "← 列表 · → 操作"
        }

        KeySetupController.Page.VERIFYING -> {
            left = "本机读取，不上传"
            right = "材料仅保存本机"
        }

        KeySetupController.Page.READY -> {
            left = "退出登录不会清除材料"
            right = "下一步：登录"
        }

        KeySetupController.Page.ERROR -> {
            left = "须使用官方 TV 3.5.0"
            right = "本机校验未通过"
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            left,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(
            right,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PermissionBottom(controller: KeySetupController) {
    val colors = LocalDuoColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KeyCard {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KeyIconBox(Icons.Outlined.Storage, KeyTone.ACCENT)
                Column(Modifier.weight(1f)) {
                    KeyCardTitle("允许访问本机文件")
                    KeyCardBody("为了在应用内双屏浏览并选择官方 TV 3.5.0 APK，需要“所有文件访问权限”。应用只读取你选中的 APK，不上传内容。")
                }
            }
        }
        KeyNote("系统授权页是 Android 系统页面，无法双屏显示；授权一次后会回到这里的双屏选择流程。", KeyTone.WARN)
        if (controller.permissionDeniedOnce) {
            KeyNote("未授予所有文件访问权限，无法浏览 APK。可以再次尝试或退出。", KeyTone.WARN)
        }
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(colors.warning, CircleShape),
            )
            Text(
                "尚未授权 · 下一步将打开系统“所有文件访问权限”页",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = colors.textTertiary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyButton(
                text = "退出",
                onClick = { controller.exit() },
                modifier = Modifier.width(104.dp).height(42.dp),
            )
            KeyButton(
                text = "授予文件访问权限",
                onClick = {
                    controller.markPermissionRequestAttempted()
                    controller.requestPermission()
                },
                modifier = Modifier.weight(1f).height(42.dp),
                primary = true,
                focusRequester = focus,
            )
        }
    }
}

@Composable
private fun SetupBottom(controller: KeySetupController) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KeyCard {
            KeyCardTitle("选择官方 UU 远程 TV 3.5.0 APK")
            KeyCardBody("应用只在本机读取 APK 内的 classes*.dex，用 SHA-256 找到 24 字节签名材料，加密保存后删除临时文件。不会安装、执行或上传 APK。")
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(LocalDuoColors.current.surface1)
                .border(1.dp, LocalDuoColors.current.outline, RoundedCornerShape(10.dp))
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Outlined.Security,
                contentDescription = null,
                tint = LocalDuoColors.current.textSecondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                "仅读取你选中的 APK · 不扫描其他文件",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = LocalDuoColors.current.textSecondary,
            )
        }
        KeyNote("官方 Android 4.46 APK 不含该材料，必须使用 TV 3.5.0。", KeyTone.WARN)
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(LocalDuoColors.current.online, CircleShape),
            )
            Text(
                "存储权限已授予 · 可在应用内双屏选择 APK",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = LocalDuoColors.current.textTertiary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyButton(
                text = "退出",
                onClick = { controller.exit() },
                modifier = Modifier.width(104.dp).height(42.dp),
            )
            KeyButton(
                text = "选择官方 TV APK",
                onClick = { controller.openPicker() },
                modifier = Modifier.weight(1f).height(42.dp),
                primary = true,
                focusRequester = focus,
            )
        }
    }
}

@Composable
private fun PickerBottom(controller: KeySetupController) {
    val colors = LocalDuoColors.current
    val zone = controller.pickerZone
    val selected = controller.selected

    Row(
        Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Left: storage volumes, matching the file-transfer local browser rail.
        Column(
            Modifier
                .width(92.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(DuoRadius.lg))
                .background(colors.surface1)
                .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.lg))
                .padding(6.dp),
        ) {
            Text(
                "位置",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.6.sp),
                color = colors.textTertiary,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 4.dp),
            )
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
            ) {
                itemsIndexed(controller.volumes, key = { _, vol -> vol.id }) { index, volume ->
                    VolumeRailItem(
                        volume = volume,
                        active = controller.currentVolume?.id == volume.id,
                        focused = zone == KeySetupController.PickerZone.VOLUMES &&
                            controller.pickerVolumeIndex == index,
                        onClick = { controller.selectVolume(volume) },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "上屏\n只读预览",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 11.sp),
                color = colors.textTertiary,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            )
        }

        // Middle: path bar + APK list.
        Column(
            Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                PickerIconButton(
                    icon = Icons.Outlined.ArrowUpward,
                    description = "上一级",
                    enabled = controller.hasParent,
                    focused = zone == KeySetupController.PickerZone.PATH && controller.pickerPathIndex == 0,
                    onClick = { controller.up() },
                    modifier = Modifier.size(30.dp),
                )
                Row(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.surface1)
                        .border(1.dp, colors.outline, RoundedCornerShape(9.dp))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        controller.breadcrumb,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                PickerIconButton(
                    icon = Icons.Outlined.Refresh,
                    description = "刷新",
                    enabled = true,
                    focused = zone == KeySetupController.PickerZone.PATH && controller.pickerPathIndex == 1,
                    onClick = { controller.refresh() },
                    modifier = Modifier.size(30.dp),
                )
            }

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DuoRadius.lg))
                    .background(colors.surface1)
                    .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.lg)),
            ) {
                PickerListHeader()
                AnimatedContent(
                    targetState = PickerListPage(
                        path = controller.currentPath,
                        entries = controller.entries,
                        loading = controller.loading,
                        error = controller.loadError,
                    ),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentKey = { it.path },
                    transitionSpec = {
                        val forward = folderDepth(targetState.path) >= folderDepth(initialState.path)
                        val direction = if (forward) 1 else -1
                        (
                            fadeIn(tween(LumaMotion.PageIn)) +
                                slideInHorizontally(tween(LumaMotion.PageIn)) { full ->
                                    if (direction > 0) full / 8 else -full / 8
                                }
                            ).togetherWith(
                            fadeOut(tween(LumaMotion.PageOut)) +
                                slideOutHorizontally(tween(110)) { full ->
                                    if (direction > 0) -full / 14 else full / 14
                                },
                        ).using(SizeTransform(clip = false))
                    },
                    label = "key-picker-list",
                ) { page ->
                    PickerListContent(
                        page = page,
                        controller = controller,
                        zone = zone,
                    )
                }
            }
        }

        // Right: selected APK preview and sticky actions; Right from the list lands here.
        Column(
            Modifier
                .width(154.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(DuoRadius.lg))
                .background(colors.surface1)
                .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.lg))
                .padding(9.dp),
        ) {
            Text(
                "已选 APK",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.6.sp),
                color = colors.textTertiary,
            )
            Spacer(Modifier.height(5.dp))
            val tag = selected?.let(::apkTag)
            Column(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected == null) colors.surface2 else colors.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (selected == null) Icons.Outlined.Security else Icons.AutoMirrored.Outlined.InsertDriveFile,
                            contentDescription = null,
                            tint = if (selected == null) colors.textTertiary else colors.accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            selected?.name ?: "尚未选择",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = if (selected == null) colors.textTertiary else colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (selected == null) "选择 .apk 文件" else
                                "${formatKeySize(selected.size)} · ${formatModified(selected.modifiedTime)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                            color = colors.textTertiary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                if (tag != null) {
                    Text(
                        tag.first,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.SemiBold),
                        color = if (tag.second) colors.error else colors.online,
                        modifier = Modifier
                            .padding(top = 5.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (tag.second) colors.error.copy(alpha = 0.14f) else colors.online.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Text(
                    when {
                        selected == null -> "仅显示文件夹与 .apk 文件"
                        tag?.second == true -> "Android 4.46 不含所需签名材料"
                        else -> "本机读取 classes*.dex 并校验指纹"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 12.sp),
                    color = if (tag?.second == true) colors.error else colors.textTertiary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            PickerActionButton(
                text = "导入并校验",
                primary = true,
                enabled = selected != null,
                focused = zone == KeySetupController.PickerZone.ACTIONS && controller.pickerActionIndex == 0,
                onClick = { controller.importSelected() },
                modifier = Modifier.fillMaxWidth().height(42.dp),
            )
            Spacer(Modifier.height(6.dp))
            PickerActionButton(
                text = if (controller.hasParent) "上一级" else "返回",
                primary = false,
                enabled = true,
                focused = zone == KeySetupController.PickerZone.ACTIONS && controller.pickerActionIndex == 1,
                onClick = { controller.pickerBackOrUp() },
                modifier = Modifier.fillMaxWidth().height(36.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "← 列表 · → 操作",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class PickerListPage(
    val path: String,
    val entries: List<LocalEntry>,
    val loading: Boolean,
    val error: String?,
)

@Composable
private fun PickerListContent(
    page: PickerListPage,
    controller: KeySetupController,
    zone: KeySetupController.PickerZone,
) {
    val colors = LocalDuoColors.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val clearance = with(density) { 7.dp.toPx() }
    var layoutReady by remember(page.path) { mutableStateOf(false) }

    LaunchedEffect(page.path, page.entries.size, page.loading) {
        if (page.loading || page.entries.isEmpty()) {
            layoutReady = false
            return@LaunchedEffect
        }
        withFrameNanos { }
        val target = controller.rowIndex.coerceIn(0, page.entries.lastIndex)
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
            runCatching { listState.scrollToItem(target) }
        }
        layoutReady = true
    }

    LaunchedEffect(page.path, page.entries.size, controller.rowIndex, layoutReady) {
        if (!layoutReady || page.loading || page.entries.isEmpty()) return@LaunchedEffect
        if (page.path != controller.currentPath) return@LaunchedEffect
        val target = controller.rowIndex.coerceIn(0, page.entries.lastIndex)
        ensurePickerRowVisible(listState, target, clearance)
    }
    when {
        page.loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent,
                )
            }
        }

        page.error != null -> {
            Box(
                Modifier.fillMaxSize().padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    page.error,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = colors.error,
                    textAlign = TextAlign.Center,
                )
            }
        }

        page.entries.isEmpty() -> {
            Column(
                Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "这个文件夹里没有 APK",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    "按 ${LocalDuoKeys.current.back} 返回上一级文件夹，或切换左侧位置。",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 13.sp),
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        else -> {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(
                    items = page.entries,
                    key = { _, entry -> entry.path },
                ) { index, entry ->
                    PickerFileRow(
                        entry = entry,
                        highlighted = controller.rowIndex == index,
                        focused = zone == KeySetupController.PickerZone.LIST &&
                            controller.rowIndex == index,
                        onClick = { controller.openEntry(entry) },
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                    )
                }
                item(key = "__picker_end_pad__") {
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

private suspend fun ensurePickerRowVisible(
    listState: LazyListState,
    target: Int,
    clearance: Float,
) {
    val info = listState.layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty()) return
    val viewportStart = info.viewportStartOffset
    val viewportEnd = info.viewportEndOffset
    val item = visible.firstOrNull { it.index == target }
    val delta = if (item != null) {
        when {
            item.offset < viewportStart + clearance -> item.offset - (viewportStart + clearance)
            item.offset + item.size > viewportEnd - clearance ->
                (item.offset + item.size) - (viewportEnd - clearance)

            else -> 0
        }
    } else {
        val spacing = info.mainAxisItemSpacing
        val first = visible.first()
        val last = visible.last()
        val stride = (last.size + spacing).coerceAtLeast(1)
        when {
            target < first.index -> {
                val targetTop = first.offset - (first.index - target) * stride
                (targetTop - (viewportStart + clearance)).toInt()
            }

            target > last.index -> {
                val targetBottom = last.offset + last.size + (target - last.index) * stride
                (targetBottom - (viewportEnd - clearance)).toInt()
            }

            else -> 0
        }
    }
    if (delta != 0) {
        listState.animateScrollBy(delta.toFloat())
    }
}

private fun folderDepth(path: String): Int =
    path.trimEnd('/').count { it == '/' }

@Composable
private fun PickerListHeader() {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .background(colors.surface3.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(22.dp))
        Text(
            "名称",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.6.sp),
            color = colors.textTertiary,
            modifier = Modifier.weight(1f),
        )
        Text(
            "大小",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.6.sp),
            color = colors.textTertiary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(52.dp),
        )
    }
}

@Composable
private fun PickerFileRow(
    entry: LocalEntry,
    highlighted: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val shape = RoundedCornerShape(8.dp)
    PickerPressable(
        onClick = onClick,
        modifier = modifier,
        radius = 8.dp,
        focused = focused,
    ) { pressed ->
        val rowBg by animateColorAsState(
            targetValue = when {
                highlighted -> colors.accentSoft
                pressed -> colors.surface3
                else -> Color.Transparent
            },
            animationSpec = tween(if (highlighted) LumaMotion.Select else LumaMotion.ValueOut),
            label = "picker-row-bg",
        )
        val rowBorder by animateColorAsState(
            targetValue = if (highlighted) colors.accent.copy(alpha = 0.25f) else Color.Transparent,
            animationSpec = tween(if (highlighted) LumaMotion.Select else LumaMotion.ValueOut),
            label = "picker-row-border",
        )
        val rowText by animateColorAsState(
            targetValue = if (highlighted) colors.textPrimary else colors.textSecondary,
            animationSpec = tween(if (highlighted) LumaMotion.Select else LumaMotion.ValueOut),
            label = "picker-row-text",
        )
        Row(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(rowBg)
                .border(1.dp, rowBorder, shape)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(22.dp), contentAlignment = Alignment.CenterStart) {
                Icon(
                    if (entry.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
                    contentDescription = null,
                    tint = if (entry.isDirectory) colors.accent else colors.textTertiary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                entry.name,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = rowText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (entry.isDirectory) "—" else formatKeySize(entry.size),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textTertiary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(52.dp),
            )
        }
    }
}

@Composable
private fun VolumeRailItem(
    volume: LocalVolume,
    active: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val shape = RoundedCornerShape(9.dp)
    val icon = when (volume.kind) {
        LocalVolumeKind.INTERNAL -> Icons.Outlined.Smartphone
        LocalVolumeKind.SD -> Icons.Outlined.SdCard
        LocalVolumeKind.USB -> Icons.Outlined.Usb
        LocalVolumeKind.OTHER -> Icons.Outlined.Storage
    }
    PickerPressable(
        onClick = onClick,
        modifier = modifier,
        radius = 9.dp,
        focused = focused,
    ) { pressed ->
        val bg by animateColorAsState(
            targetValue = when {
                active -> colors.accentSoft
                pressed -> colors.surface3
                else -> Color.Transparent
            },
            animationSpec = tween(LumaMotion.Select),
            label = "volume-bg",
        )
        val borderColor by animateColorAsState(
            targetValue = if (active) colors.accent.copy(alpha = 0.3f) else Color.Transparent,
            animationSpec = tween(LumaMotion.Select),
            label = "volume-border",
        )
        val fg by animateColorAsState(
            targetValue = if (active) colors.accent else colors.textSecondary,
            animationSpec = tween(LumaMotion.Select),
            label = "volume-fg",
        )
        Row(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(bg)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
            Text(
                volume.label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PickerIconButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val shape = RoundedCornerShape(9.dp)
    PickerPressable(
        onClick = onClick,
        modifier = modifier,
        radius = 9.dp,
        focused = focused,
        enabled = enabled,
    ) { pressed ->
        val bg by animateColorAsState(
            targetValue = if (pressed) colors.surface3 else colors.surface2,
            animationSpec = tween(LumaMotion.Select),
            label = "picker-icon-bg",
        )
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(bg)
                .border(1.dp, colors.outline, shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = description,
                tint = if (enabled) colors.textSecondary else colors.textTertiary.copy(alpha = 0.38f),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun PickerActionButton(
    text: String,
    primary: Boolean,
    enabled: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val shape = RoundedCornerShape(DuoRadius.lg)
    PickerPressable(
        onClick = onClick,
        modifier = modifier,
        radius = DuoRadius.lg,
        focused = focused,
        enabled = enabled,
    ) { pressed ->
        val bg by animateColorAsState(
            targetValue = when {
                !enabled -> colors.surface2
                primary -> if (pressed) colors.accent.copy(alpha = 0.86f) else colors.accent
                pressed -> colors.surface3
                else -> colors.surface2
            },
            animationSpec = tween(LumaMotion.Select),
            label = "picker-action-bg",
        )
        val borderColor by animateColorAsState(
            targetValue = if (primary && enabled) colors.accent else colors.outline,
            animationSpec = tween(LumaMotion.Select),
            label = "picker-action-border",
        )
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(bg)
                .border(1.dp, borderColor, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = when {
                    !enabled -> colors.textTertiary.copy(alpha = 0.55f)
                    primary -> colors.onAccent
                    else -> colors.textPrimary
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PickerPressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 12.dp,
    focused: Boolean = false,
    enabled: Boolean = true,
    content: @Composable BoxScope.(pressed: Boolean) -> Unit,
) {
    DuoPressable(
        onClick = onClick,
        modifier = modifier,
        radius = radius,
        focused = focused,
        enabled = enabled,
        pressScale = 0.97f,
        content = content,
    )
}

@Composable
private fun VerifyingBottom(controller: KeySetupController) {
    val colors = LocalDuoColors.current
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KeyCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "正在读取 classes*.dex 并校验指纹…",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.textPrimary,
                    )
                    Text(
                        controller.selected?.name ?: "官方 TV APK",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    Text(
                        "完成后 24 字节签名材料会加密保存，临时文件立即删除。",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 13.sp),
                        color = colors.textTertiary,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                }
            }
        }
        KeyNote("请勿退出应用或断开连接。", KeyTone.WARN)
    }
}

@Composable
private fun ReadyBottom(controller: KeySetupController) {
    val colors = LocalDuoColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DuoRadius.xl))
                .background(colors.online.copy(alpha = 0.14f))
                .border(1.dp, colors.online.copy(alpha = 0.24f), RoundedCornerShape(DuoRadius.xl))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(42.dp)
                    .background(colors.online.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = colors.online,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "签名材料已加密保存",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.online,
                )
                Text(
                    "指纹 ${controller.fingerprintPrefix ?: BuildConfig.UU_KEY_FINGERPRINT.take(8)}… · 24 字节 · 仅保存在本机",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        KeyCard {
            KeyCardTitle("接下来：登录 UU 远程账号")
            KeyCardBody("登录页支持手机扫码与短信验证码；二维码只在上屏展示，操作在下屏完成。")
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyButton(
                text = "重新导入",
                onClick = { controller.reimport() },
                modifier = Modifier.width(110.dp).height(42.dp),
            )
            KeyButton(
                text = "继续登录",
                onClick = { controller.continueToLogin() },
                modifier = Modifier.weight(1f).height(42.dp),
                primary = true,
                focusRequester = focus,
            )
        }
    }
}

@Composable
private fun ErrorBottom(controller: KeySetupController) {
    val colors = LocalDuoColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DuoRadius.lg))
                .background(colors.error.copy(alpha = 0.14f))
                .border(1.dp, colors.error.copy(alpha = 0.24f), RoundedCornerShape(DuoRadius.lg))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                controller.errorMessage ?: "无法从该 APK 提取有效签名材料",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.error,
            )
            Text(
                "请确认选择的是官方 UU 远程 TV 3.5.0 APK，而不是 Android 4.46 或其他安装包。",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 15.sp),
                color = colors.error.copy(alpha = 0.9f),
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        KeyCard {
            Text(
                controller.selected?.name ?: "所选文件",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            KeyCardBody("未保存任何材料。你可以回到文件列表重新选择官方 TV 3.5.0 安装包。")
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyButton(
                text = "退出",
                onClick = { controller.exit() },
                modifier = Modifier.width(96.dp).height(42.dp),
            )
            KeyButton(
                text = "重新选择 APK",
                onClick = { controller.backToPicker() },
                modifier = Modifier.weight(1f).height(42.dp),
                primary = true,
                focusRequester = focus,
            )
        }
    }
}

@Composable
private fun KeyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
) {
    val colors = LocalDuoColors.current
    LumaFocusable(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = DuoRadius.lg,
        enabled = enabled,
        focusRequester = focusRequester,
        outerRing = true,
    ) { focused ->
        val bg by animateColorAsState(
            targetValue = when {
                !enabled -> colors.surface2
                primary -> colors.accent
                focused -> colors.surface3
                else -> colors.surface2
            },
            animationSpec = tween(LumaMotion.Select),
            label = "keysetup-button-bg",
        )
        val borderColor by animateColorAsState(
            targetValue = if (primary && enabled) colors.accent else colors.outline,
            animationSpec = tween(LumaMotion.Select),
            label = "keysetup-button-border",
        )
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(DuoRadius.lg))
                .background(bg)
                .border(1.dp, borderColor, RoundedCornerShape(DuoRadius.lg)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = when {
                    !enabled -> colors.textTertiary.copy(alpha = 0.5f)
                    primary -> colors.onAccent
                    else -> colors.textPrimary
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun KeyCard(content: @Composable () -> Unit) {
    val colors = LocalDuoColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DuoRadius.xl))
            .background(colors.surface1)
            .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.xl))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        content()
    }
}

@Composable
private fun KeyCardTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = LocalDuoColors.current.textPrimary,
    )
}

@Composable
private fun KeyCardBody(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
        ),
        color = LocalDuoColors.current.textSecondary,
        modifier = Modifier.padding(top = 5.dp),
    )
}

@Composable
private fun KeyIconBox(icon: ImageVector, tone: KeyTone) {
    val colors = LocalDuoColors.current
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(DuoRadius.lg))
            .background(toneSoft(tone, colors)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = toneColor(tone, colors),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun KeyNote(text: String, tone: KeyTone) {
    val colors = LocalDuoColors.current
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            lineHeight = 15.sp,
        ),
        color = toneColor(tone, colors),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(toneSoft(tone, colors))
            .border(1.dp, toneColor(tone, colors).copy(alpha = 0.22f), RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
    )
}

@Composable
private fun KeyChip(text: String, tone: KeyTone) {
    val colors = LocalDuoColors.current
    val neutral = tone == KeyTone.NEUTRAL
    Row(
        Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(DuoRadius.pill))
            .background(if (neutral) colors.surface1 else toneSoft(tone, colors))
            .border(
                1.dp,
                if (neutral) colors.outline else toneColor(tone, colors).copy(alpha = 0.25f),
                RoundedCornerShape(DuoRadius.pill),
            )
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = if (neutral) colors.textSecondary else toneColor(tone, colors),
            maxLines = 1,
        )
    }
}

private fun toneColor(tone: KeyTone, colors: DuoColors): Color = when (tone) {
    KeyTone.NEUTRAL -> colors.textSecondary
    KeyTone.ACCENT -> colors.accent
    KeyTone.OK -> colors.online
    KeyTone.WARN -> colors.warning
    KeyTone.ERROR -> colors.error
}

private fun toneSoft(tone: KeyTone, colors: DuoColors): Color = when (tone) {
    KeyTone.NEUTRAL -> colors.surface1
    KeyTone.ACCENT -> colors.accentSoft
    KeyTone.OK -> colors.online.copy(alpha = 0.14f)
    KeyTone.WARN -> colors.warning.copy(alpha = 0.14f)
    KeyTone.ERROR -> colors.error.copy(alpha = 0.14f)
}

private fun formatKeySize(bytes: Long): String {
    if (bytes < 0) return "—"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

private fun formatModified(seconds: Long): String {
    if (seconds <= 0L) return "—"
    return runCatching {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(seconds * 1000L))
    }.getOrDefault("—")
}

private fun looksLikeAndroid446(name: String): Boolean =
    name.contains("4.46") || (name.contains("android", ignoreCase = true) && !name.contains("tv", ignoreCase = true))

private fun apkTag(entry: LocalEntry): Pair<String, Boolean>? {
    if (entry.isDirectory) return null
    val lower = entry.name.lowercase()
    return when {
        lower.contains("3.5.0") || lower.contains("tvproduction") -> "TV 3.5.0" to false
        lower.contains("4.46") -> "Android" to true
        else -> null
    }
}
