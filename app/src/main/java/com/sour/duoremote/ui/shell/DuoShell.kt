// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.shell

import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.R
import com.sour.duoremote.ui.luma.DuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LocalDuoFocusMemory
import com.sour.duoremote.ui.luma.LumaMetrics
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.luma.LumaValueText
import kotlinx.coroutines.delay

enum class DuoDestination(
    val label: String,
    val icon: ImageVector,
) {
    DEVICES("设备", Icons.Outlined.Monitor),
    FILES("文件", Icons.Outlined.Folder),
    SETTINGS("设置", Icons.Outlined.Settings),
    ACCOUNT("账号", Icons.Outlined.Person),
}

/**
 * Files are only reachable while a session exists and the shell is not shown, so a rail
 * entry would be permanently inert. Keep the destination enum for route mapping only.
 */
val RailDestinations = listOf(
    DuoDestination.DEVICES,
    DuoDestination.SETTINGS,
    DuoDestination.ACCOUNT,
)

data class DuoAction(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    /** Optional focus target so pages can route Up/Down to and from the app bar action. */
    val focusRequester: FocusRequester? = null,
    val focusProperties: FocusProperties.() -> Unit = {},
)

data class DuoKeyHint(val key: String, val label: String)

enum class DuoModeTone {
    LOCAL,
    PASSTHROUGH,
    MENU,
}

@Composable
private fun DuoModeTone.color(): Color = when (this) {
    DuoModeTone.LOCAL -> LumaColors.Accent
    DuoModeTone.PASSTHROUGH -> LumaColors.Signal
    DuoModeTone.MENU -> LumaColors.Warning
}

/**
 * Fixed browse shell transplanted from LumaDuo: 64dp rail, 44dp app bar, flexible
 * content and 28dp mode bar. All controls live on the bottom display; the top screen
 * is a read-only context mirror.
 */
@Composable
fun LumaDuoShell(
    destination: DuoDestination,
    onDestinationChange: (DuoDestination) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    memberLabel: String? = null,
    memberTone: Color = LumaColors.Vip,
    actions: List<DuoAction> = emptyList(),
    modeLabel: String = "手柄：下屏",
    modeHint: String? = null,
    modeTone: DuoModeTone = DuoModeTone.LOCAL,
    keyHints: List<DuoKeyHint> = listOf(
        DuoKeyHint(DuoKeys.ConfirmLabel, "选择"),
        DuoKeyHint(DuoKeys.BackLabel, "返回"),
    ),
    overlayOpen: Boolean = false,
    pageFormOpen: Boolean = false,
    showUpdateBadge: Boolean = false,
    onUpdateClick: () -> Unit = {},
    contentFocus: FocusRequester? = null,
    content: @Composable () -> Unit,
) {
    val requesters = remember {
        DuoDestination.entries.associateWith { FocusRequester() }
    }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val view = LocalView.current
    val focusMemory = LocalDuoFocusMemory.current
    val focusCount = focusMemory?.focusCount ?: 0

    /**
     * Compose can ignore a FocusRequester for the rail on a touch-mode launch (the user
     * tapped the launcher icon). Focus the page's first control instead. Do not bounce back
     * with moveFocus(Left): that transition can leave the rail focused while the ring stays
     * on the page entry, so the first "right" after a page switch looks dead.
     */
    suspend fun claimShellFocus() {
        view.requestFocus()
        delay(50)
        // A control may already own focus: the user switched pages from the rail and kept
        // moving, or a previous request landed. Stealing focus back to the rail item of the
        // now-selected page would snap the ring backwards (e.g. Settings -> Account).
        if ((focusMemory?.focusCount ?: 0) > 0) return
        requesters[destination]?.requestFocus()
        if ((focusMemory?.focusCount ?: 0) > 0) return
        contentFocus?.requestFocus()
    }

    LaunchedEffect(destination, pageFormOpen) {
        // Do not require this window to be the system-focused display: launching from the
        // top-screen launcher leaves FocusedDisplayId=0 while the bottom Presentation is
        // still the interactive UI. Request focus regardless; a failed request is harmless.
        if (overlayOpen) return@LaunchedEffect
        delay(120)
        claimShellFocus()
    }
    LaunchedEffect(windowFocused) {
        // Re-claim the rail when this window becomes the active one, but never on focus loss.
        if (!windowFocused || overlayOpen) return@LaunchedEffect
        delay(120)
        claimShellFocus()
    }
    // Launching from the second-screen launcher can drop the first request even though the
    // window reports focus. Retry until a control actually holds focus; never fight a tree
    // that already has one, and never pull focus back while the user is working.
    LaunchedEffect(destination, overlayOpen, focusCount == 0) {
        if (overlayOpen || focusCount > 0) return@LaunchedEffect
        repeat(6) { attempt ->
            delay(if (attempt == 0) 500L else 350L)
            if ((focusMemory?.focusCount ?: 0) > 0) return@LaunchedEffect
            claimShellFocus()
        }
    }
    // Launching while the screen is off (or waking a display that was already on before the
    // composition) leaves Compose without a focused node: window focus never changes, so the
    // effect above has already run and was discarded. Re-claim the rail when the display turns
    // back on; otherwise the first gamepad press only grants default focus to the first item.
    val currentDestination by rememberUpdatedState(destination)
    val overlayVisible by rememberUpdatedState(overlayOpen)
    DisposableEffect(view) {
        val manager = view.context.getSystemService(DisplayManager::class.java)
        val displayId = view.display?.displayId ?: Display.DEFAULT_DISPLAY
        var lastState = manager?.getDisplay(displayId)?.state
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(id: Int) {
                if (id != displayId) return
                val state = manager?.getDisplay(id)?.state ?: return
                if (state == lastState) return
                lastState = state
                if (state != Display.STATE_ON || overlayVisible) return
                view.post {
                    view.requestFocus()
                    view.postDelayed({ requesters[currentDestination]?.requestFocus() }, 50)
                }
            }
        }
        manager?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose { manager?.unregisterDisplayListener(listener) }
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(LumaColors.Bg),
    ) {
        val compact = maxWidth < 600.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                DuoRail(
                    destination = destination,
                    onDestinationChange = onDestinationChange,
                    requesters = requesters,
                    compact = compact,
                    contentFocus = contentFocus,
                    memberLabel = memberLabel,
                    memberTone = memberTone,
                    showUpdateBadge = showUpdateBadge,
                    onUpdateClick = onUpdateClick,
                )
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    DuoAppBar(
                        title = title,
                        subtitle = subtitle,
                        actions = actions,
                        compact = compact,
                    )
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        content()
                    }
                }
            }
            DuoModeBar(
                label = modeLabel,
                hint = modeHint,
                tone = modeTone,
                keyHints = keyHints,
            )
        }
    }
}

@Composable
private fun DuoRail(
    destination: DuoDestination,
    onDestinationChange: (DuoDestination) -> Unit,
    requesters: Map<DuoDestination, FocusRequester>,
    compact: Boolean,
    contentFocus: FocusRequester?,
    memberLabel: String?,
    memberTone: Color,
    showUpdateBadge: Boolean,
    onUpdateClick: () -> Unit,
) {
    val outlineColor = LumaColors.Outline
    val focusManager = LocalFocusManager.current
    val updateFocus = remember { FocusRequester() }
    Column(
        Modifier
            // A focused rail item now draws its ring outside the pill, so the rail gets a
            // few extra dp on the right and a wider inset to keep the halo off the screen
            // edge instead of clipping it.
            .width(if (compact) 52.dp else LumaMetrics.RailWidth + 4.dp)
            .fillMaxHeight()
            .background(LumaColors.Surface2)
            .drawBehind {
                drawLine(
                    color = outlineColor,
                    start = Offset(size.width - 1f, 0f),
                    end = Offset(size.width - 1f, size.height),
                    strokeWidth = 1f,
                )
            }
            .padding(vertical = 8.dp, horizontal = if (compact) 5.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_brand_icon),
            contentDescription = "DuoRemote",
            modifier = Modifier
                .padding(top = 2.dp, bottom = if (compact) 6.dp else 10.dp)
                .size(if (compact) 30.dp else 38.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        RailDestinations.forEach { item ->
            val selected = item == destination
            val selfFocus = requesters.getValue(item)
            LumaFocusable(
                onClick = {
                    // Pointer activation does not move focus by itself; claim the rail item
                    // before the destination recomposes so the ring never lands on a stale row.
                    runCatching { selfFocus.requestFocus() }
                    if (selected) {
                        focusManager.moveFocus(FocusDirection.Right)
                    } else {
                        onDestinationChange(item)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 48.dp else 56.dp)
                    .padding(vertical = 2.dp),
                cornerRadius = 8.dp,
                focusRequester = selfFocus,
                // Hug the pill instead of drawing inside it; padding above keeps it clear
                // of the screen edge.
                outerRing = true,
                // Right must enter the page content, not the top-right refresh action:
                // spatial search otherwise picks the app bar when the two share a row.
                extraFocusProperties = {
                    if (contentFocus != null) right = contentFocus
                    if (item == RailDestinations.last() && showUpdateBadge) {
                        down = updateFocus
                    }
                },
            ) { focused ->
                val background by animateColorAsState(
                    targetValue = when {
                        selected -> LumaColors.AccentSoft
                        focused -> LumaColors.Surface3
                        else -> Color.Transparent
                    },
                    animationSpec = tween(LumaMotion.Select),
                    label = "rail-bg",
                )
                val foreground by animateColorAsState(
                    targetValue = if (selected) LumaColors.Accent else LumaColors.Secondary,
                    animationSpec = tween(LumaMotion.Select),
                    label = "rail-fg",
                )
                val marker by animateFloatAsState(
                    targetValue = if (selected) 1f else 0f,
                    animationSpec = tween(LumaMotion.Select),
                    label = "rail-marker",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(LumaShapes.control)
                        .background(background),
                ) {
                    if (marker > 0.01f) {
                        Box(
                            Modifier
                                .align(Alignment.CenterStart)
                                .width(3.dp)
                                .height(20.dp)
                                .graphicsLayer { alpha = marker }
                                .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                                .background(LumaColors.Accent),
                        )
                    }
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            modifier = Modifier.size(if (compact) 20.dp else 22.dp),
                            tint = foreground,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = item.label,
                            style = LumaType.micro,
                            color = foreground,
                            maxLines = 1,
                        )
                    }
                    // The membership badge used to sit top-right of the app bar. Tuck it into
                    // the account button instead: an overlay does not change the button size.
                    if (item == DuoDestination.ACCOUNT && memberLabel != null) {
                        Text(
                            text = memberLabel,
                            style = LumaType.micro.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 8.sp,
                            ),
                            color = memberTone,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 3.dp, end = 3.dp)
                                .clip(LumaShapes.chip)
                                .background(LumaColors.Surface1.copy(alpha = 0.92f))
                                .padding(horizontal = 3.dp, vertical = 1.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        AnimatedVisibility(
            visible = showUpdateBadge,
            enter = fadeIn(tween(LumaMotion.TabIn)) +
                slideInVertically(tween(LumaMotion.TabIn)) { it / 4 },
            exit = fadeOut(tween(LumaMotion.TabOut)) +
                slideOutVertically(tween(LumaMotion.TabOut)) { it / 4 },
        ) {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(6.dp))
                LumaFocusable(
                    onClick = onUpdateClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp),
                    cornerRadius = 12.dp,
                    focusRequester = updateFocus,
                    outerRing = true,
                    extraFocusProperties = {
                        up = requesters.getValue(RailDestinations.last())
                        down = updateFocus
                        left = updateFocus
                        right = updateFocus
                    },
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(50))
                            .background(LumaColors.Accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "新版本",
                            color = LumaColors.OnAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DuoAppBar(
    title: String,
    subtitle: String?,
    actions: List<DuoAction>,
    compact: Boolean,
) {
    val outlineColor = LumaColors.Outline
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (compact) 40.dp else LumaMetrics.AppBarHeight)
            .background(LumaColors.Surface1)
            .drawBehind {
                drawLine(
                    color = outlineColor,
                    start = Offset(0f, size.height - 1f),
                    end = Offset(size.width, size.height - 1f),
                    strokeWidth = 1f,
                )
            }
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LumaValueText(
                value = title,
                style = LumaType.titleM,
                color = LumaColors.Text,
                modifier = Modifier.weight(1f, fill = false),
                contentAlignment = Alignment.CenterStart,
            )
            if (subtitle != null && !compact) {
                LumaValueText(
                    value = subtitle,
                    style = LumaType.micro,
                    color = LumaColors.Tertiary,
                    modifier = Modifier.weight(1f, fill = false),
                    contentAlignment = Alignment.CenterStart,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            actions.forEach { action ->
                LumaFocusable(
                    onClick = action.onClick,
                    modifier = Modifier.size(if (compact) 36.dp else LumaMetrics.TouchTarget),
                    cornerRadius = 8.dp,
                    focusRequester = action.focusRequester,
                    extraFocusProperties = action.focusProperties,
                ) { focused ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(LumaShapes.control)
                            .background(if (focused) LumaColors.Surface3 else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = action.contentDescription,
                            modifier = Modifier.size(18.dp),
                            tint = LumaColors.Secondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DuoModeBar(
    label: String,
    hint: String?,
    tone: DuoModeTone,
    keyHints: List<DuoKeyHint>,
) {
    val outlineColor = LumaColors.Outline
    Row(
        Modifier
            .fillMaxWidth()
            .height(LumaMetrics.ModeBarHeight)
            .background(LumaColors.Surface1)
            .drawBehind {
                drawLine(
                    color = outlineColor,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1f,
                )
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(50))
                .background(tone.color()),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = LumaType.micro,
            color = LumaColors.Secondary,
            maxLines = 1,
        )
        if (hint != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "· $hint",
                style = LumaType.micro,
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            keyHints.forEach { keyHint ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = keyHint.key,
                        style = LumaType.micro.copy(fontWeight = FontWeight.SemiBold),
                        color = LumaColors.Accent,
                        modifier = Modifier
                            .clip(LumaShapes.chip)
                            .background(LumaColors.Surface3)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                    Text(
                        text = keyHint.label,
                        style = LumaType.micro,
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Shared content inset for pages inside the browse shell. */
@Composable
fun DuoPagePadding(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = LumaMetrics.PagePadding, vertical = 10.dp)
            .widthIn(max = 960.dp),
    ) {
        content()
    }
}
