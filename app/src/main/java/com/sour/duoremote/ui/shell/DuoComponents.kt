// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sour.duoremote.ui.luma.LocalDuoFocusMemory
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.luma.LumaValueText
import kotlinx.coroutines.delay

@Composable
fun DuoSectionHeader(
    title: String,
    meta: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = LumaType.label,
            color = LumaColors.Text,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = meta,
            style = LumaType.micro,
            color = LumaColors.Tertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DuoEmpty(
    title: String,
    detail: String? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = LumaType.bodyM,
            color = LumaColors.Secondary,
        )
        if (detail != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = detail,
                style = LumaType.caption,
                color = LumaColors.Tertiary,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(12.dp))
            action()
        }
    }
}

@Composable
fun DuoInfoPanel(
    modifier: Modifier = Modifier,
    title: String,
    rows: List<Pair<String, String>>,
) {
    Column(
        modifier
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .padding(12.dp),
    ) {
        Text(
            text = title,
            style = LumaType.label,
            color = LumaColors.Text,
        )
        Spacer(Modifier.height(8.dp))
        rows.forEach { (label, value) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                Text(
                    text = label,
                    style = LumaType.caption,
                    color = LumaColors.Tertiary,
                    modifier = Modifier.width(58.dp),
                )
                Text(
                    text = value,
                    style = LumaType.caption,
                    color = LumaColors.Secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * One settings row. The whole row is a focus target; A opens the value picker, and
 * switches are represented by their current value.
 */
@Composable
fun DuoSettingRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    isSwitch: Boolean = false,
    switchOn: Boolean = false,
    isSubpage: Boolean = false,
    enabled: Boolean = true,
    locked: Boolean = false,
    lockLabel: String? = null,
    /** The row offers at least one paid option; mark the card itself. */
    paid: Boolean = false,
    danger: Boolean = false,
    tag: String? = null,
    outerRing: Boolean = false,
    focusRequester: FocusRequester? = null,
    onFocused: ((Boolean) -> Unit)? = null,
    extraFocusProperties: FocusProperties.() -> Unit = {},
    onActivate: (() -> Unit)? = null,
    onAdjust: ((Int) -> Unit)? = null,
) {
    val clickable = enabled && onActivate != null
    LumaFocusable(
        onClick = { onActivate?.invoke() },
        enabled = clickable,
        focusRequester = focusRequester,
        onFocused = onFocused,
        extraFocusProperties = extraFocusProperties,
        onNavigateKey = { key ->
            if (enabled && onAdjust != null) {
                when (key) {
                    Key.DirectionLeft -> {
                        onAdjust(-1)
                        true
                    }
                    Key.DirectionRight -> {
                        onAdjust(1)
                        true
                    }
                    else -> false
                }
            } else {
                false
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        cornerRadius = 8.dp,
        outerRing = outerRing,
    ) { focused ->
        val rowBackground by animateColorAsState(
            targetValue = if (focused) LumaColors.Surface3 else Color.Transparent,
            animationSpec = tween(LumaMotion.Select),
            label = "setting-row-bg",
        )
        Row(
            Modifier
                .fillMaxSize()
                .clip(LumaShapes.control)
                .background(rowBackground)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = LumaType.bodyM,
                        color = when {
                            danger -> LumaColors.Error
                            !enabled -> LumaColors.Disabled
                            else -> LumaColors.Text
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (locked) {
                        Spacer(Modifier.width(6.dp))
                        DuoChip(lockLabel ?: "VIP", LumaColors.Vip)
                    } else if (paid) {
                        Spacer(Modifier.width(6.dp))
                        DuoChip("VIP", LumaColors.Vip)
                    }
                    if (tag != null) {
                        Spacer(Modifier.width(6.dp))
                        DuoChip(tag, LumaColors.Tertiary)
                    }
                }
                if (detail != null) {
                    Text(
                        text = detail,
                        style = LumaType.micro,
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isSwitch) {
                val trackColor by animateColorAsState(
                    targetValue = if (switchOn) LumaColors.Accent else LumaColors.Surface4,
                    animationSpec = tween(LumaMotion.Select),
                    label = "switch-track",
                )
                val thumbColor by animateColorAsState(
                    targetValue = if (switchOn) LumaColors.OnAccent else LumaColors.Secondary,
                    animationSpec = tween(LumaMotion.Select),
                    label = "switch-thumb",
                )
                val thumbOffset by animateDpAsState(
                    targetValue = if (switchOn) 18.dp else 2.dp,
                    animationSpec = tween(LumaMotion.Select),
                    label = "switch-offset",
                )
                Box(
                    Modifier
                        .size(width = 36.dp, height = 20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(trackColor),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        Modifier
                            .offset(x = thumbOffset)
                            .size(16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(thumbColor),
                    )
                }
            } else {
                if (onAdjust != null && focused) {
                    Text("‹", style = LumaType.caption, color = LumaColors.Accent)
                    Spacer(Modifier.width(4.dp))
                }
                LumaValueText(
                    value = value,
                    style = LumaType.bodyM.copy(fontWeight = FontWeight.Medium),
                    color = when {
                        danger -> LumaColors.Error
                        locked -> LumaColors.Vip
                        clickable || onAdjust != null -> LumaColors.Accent
                        else -> LumaColors.Secondary
                    },
                )
                if (onAdjust != null && focused) {
                    Spacer(Modifier.width(4.dp))
                    Text("›", style = LumaType.caption, color = LumaColors.Accent)
                } else if (isSubpage) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = LumaColors.Tertiary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun DuoChip(
    text: String,
    tone: Color = LumaColors.Accent,
) {
    Text(
        text = text,
        style = LumaType.micro.copy(fontWeight = FontWeight.Medium),
        color = tone,
        modifier = Modifier
            .clip(LumaShapes.chip)
            .background(tone.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        maxLines = 1,
    )
}

/** Requests focus on the first control of a plain overlay after it is laid out. */
@Composable
fun rememberOverlayInitialFocus(): FocusRequester {
    val requester = remember { FocusRequester() }
    val view = LocalView.current
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { view.requestFocus() }
        runCatching { requester.requestFocus() }
        delay(250)
        runCatching { requester.requestFocus() }
    }
    return requester
}

/**
 * In-window modal. The bottom Presentation must keep ownership of its display, so no
 * android.app.Dialog / Popup is used here.
 */
@Composable
fun DuoOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 420.dp,
    onPanelKey: ((KeyEvent) -> Boolean)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val panelFocus = remember { FocusRequester() }
    val focusMemory = LocalDuoFocusMemory.current
    val restoreFocus = remember { focusMemory?.last }
    val view = LocalView.current

    DisposableEffect(Unit) {
        onDispose {
            val target = restoreFocus ?: return@onDispose
            view.post { runCatching { target.requestFocus() } }
        }
    }

    LaunchedEffect(Unit) {
        if (onPanelKey != null) {
            withFrameNanos { }
            runCatching { panelFocus.requestFocus() }
        }
    }

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(LumaMotion.OverlayIn),
        label = "duo-overlay-in",
    )

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f * progress))
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onDismiss() })
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .widthIn(max = width)
                .fillMaxWidth(0.92f)
                .heightIn(max = 372.dp)
                .graphicsLayer {
                    alpha = progress
                    scaleX = 0.97f + 0.03f * progress
                    scaleY = 0.97f + 0.03f * progress
                }
                .clip(RoundedCornerShape(16.dp))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(16.dp))
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    onPanelKey?.invoke(event) == true
                }
                .then(
                    if (onPanelKey != null) {
                        Modifier.focusRequester(panelFocus).focusable()
                    } else {
                        Modifier
                    },
                )
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { })
                }
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            content()
        }
    }
}

@Composable
fun DuoConfirmPanel(
    title: String,
    body: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    danger: Boolean = true,
    cancelLabel: String = "取消",
    accent: Boolean = danger,
    cancelFocus: FocusRequester? = null,
) {
    Column {
        Text(title, style = LumaType.titleM, color = LumaColors.Text)
        Spacer(Modifier.height(6.dp))
        Text(body, style = LumaType.caption, color = LumaColors.Secondary)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            DuoTextButton(
                cancelLabel,
                onClick = onCancel,
                focusRequester = cancelFocus,
                modifier = Modifier.weight(1f),
            )
            DuoTextButton(
                confirmLabel,
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                accent = accent,
                danger = danger,
            )
        }
    }
}

@Composable
fun DuoTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocused: ((Boolean) -> Unit)? = null,
    extraFocusProperties: FocusProperties.() -> Unit = {},
) {
    LumaFocusable(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        // Match the 8dp `LumaShapes.control` fill; a 10dp ring radius left the corners
        // visibly outside the button on the device filters.
        cornerRadius = 8.dp,
        focusRequester = focusRequester,
        onFocused = onFocused,
        outerRing = true,
        extraFocusProperties = extraFocusProperties,
    ) { focused ->
        val background by animateColorAsState(
            targetValue = when {
                !enabled -> LumaColors.Surface1
                danger -> LumaColors.Error.copy(alpha = if (focused) 0.22f else 0.12f)
                accent -> LumaColors.Accent
                focused -> LumaColors.Surface3
                else -> LumaColors.Surface1
            },
            animationSpec = tween(LumaMotion.Select),
            label = "button-bg",
        )
        val outline by animateColorAsState(
            targetValue = when {
                !enabled -> LumaColors.Outline
                danger -> LumaColors.Error.copy(alpha = 0.6f)
                accent -> LumaColors.Accent
                // No white border when focused: the outer focus ring already marks focus.
                // Keeping both read as two concentric rings on the dark (unselected) buttons.
                else -> LumaColors.Outline
            },
            animationSpec = tween(LumaMotion.Select),
            label = "button-outline",
        )
        val contentColor by animateColorAsState(
            targetValue = when {
                !enabled -> LumaColors.Disabled
                danger -> LumaColors.Error
                accent -> LumaColors.OnAccent
                else -> LumaColors.Text
            },
            animationSpec = tween(LumaMotion.Select),
            label = "button-fg",
        )
        Box(
            Modifier
                .fillMaxSize()
                .clip(LumaShapes.control)
                .background(background)
                .border(
                    1.dp,
                    outline,
                    LumaShapes.control,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = LumaType.bodyM.copy(fontWeight = FontWeight.Medium),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}
