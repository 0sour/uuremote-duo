package com.sour.duoremote.ui.streaming

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.protocol.rtc.RtcRuntime
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.session.NativeTouchPoint
import com.sour.duoremote.session.RemoteCursorShape
import com.sour.duoremote.session.StreamStats
import com.sour.duoremote.ui.input.VideoTouchMapper
import com.sour.duoremote.ui.input.VideoTouchPoint
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.theme.DuoMonoStyle
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun RemoteVideo(
    track: VideoTrack,
    modifier: Modifier = Modifier,
    directTouch: Boolean = false,
    touchpadMode: Boolean = false,
    cursorVisible: Boolean = false,
    cursorShape: RemoteCursorShape? = null,
    session: SessionController? = null,
    onCursorMove: ((Float, Float) -> Unit)? = null,
    cursor: () -> Pair<Float, Float> = { 0.5f to 0.5f },
    onTouchpadCursor: ((Float, Float) -> Unit)? = null,
    touchpadSensitivity: Float = 1f,
    onFirstFrame: () -> Unit = {},
    scale: String = "fit",
    rotationDegrees: Int = 0,
) {
    val context = LocalContext.current
    var firstFrame by remember(track) { mutableStateOf(false) }
    var frameSize by remember(track) { mutableStateOf(0 to 0) }
    val videoSize = remember(track) { AtomicReference(0 to 0) }
    val extraRotation = rememberUpdatedState(rotationDegrees)
    val lastRotationKey = remember(track) { AtomicReference<Triple<Int, Int, Int>?>(null) }
    val mainHandler = remember(track) { Handler(Looper.getMainLooper()) }
    val renderer = remember(track) {
        SurfaceViewRenderer(context).apply {
            init(
                RtcRuntime.eglBase.eglBaseContext,
                object : RendererCommon.RendererEvents {
                    override fun onFirstFrameRendered() {
                        mainHandler.post {
                            firstFrame = true
                            onFirstFrame()
                        }
                    }

                    override fun onFrameResolutionChanged(
                        videoWidth: Int,
                        videoHeight: Int,
                        rotation: Int,
                    ) {
                        val normalized = ((rotation % 360) + 360) % 360
                        val rotatedWidth = if (normalized == 90 || normalized == 270) videoHeight else videoWidth
                        val rotatedHeight = if (normalized == 90 || normalized == 270) videoWidth else videoHeight
                        videoSize.set(rotatedWidth to rotatedHeight)
                        mainHandler.post {
                            val next = rotatedWidth to rotatedHeight
                            if (frameSize != next) frameSize = next
                        }
                    }
                },
            )
            setScalingType(scalingType(scale))
            // Avoid fixed-size surface races when resolution/rotation changes mid-session;
            // the Compose layer already sizes the view to the frame aspect.
            setEnableHardwareScaler(false)
            setMirror(false)
        }
    }
    LaunchedEffect(renderer, scale) {
        renderer.setScalingType(scalingType(scale))
    }
    LaunchedEffect(renderer, rotationDegrees) {
        // 180° is implemented with horizontal + vertical mirroring so the frame layout and
        // resolution callbacks stay untouched (and never crop/scale the desktop).
        val mirrored = ((rotationDegrees % 360) + 360) % 360 == 180
        renderer.setMirror(mirrored)
        runCatching {
            val field = SurfaceViewRenderer::class.java.getDeclaredField("eglRenderer")
            field.isAccessible = true
            val egl = field.get(renderer)
            egl?.javaClass?.getMethod("setMirrorVertically", Boolean::class.javaPrimitiveType)
                ?.invoke(egl, mirrored)
        }
    }
    DisposableEffect(renderer, track, session) {
        val sink = object : VideoSink {
            override fun onFrame(frame: VideoFrame) {
                session?.onVideoFrame()
                // 180° uses mirroring on the EGL renderer (no frame metadata change).
                // 90°/270° wrap the frame rotation metadata.
                val extra = (((extraRotation.value % 360) + 360) % 360)
                val buffer = frame.buffer
                val baseRotation = frame.rotation
                val wrapRotation = extra == 90 || extra == 270
                val targetRotation = if (wrapRotation) {
                    (((baseRotation + extra) % 360) + 360) % 360
                } else {
                    baseRotation
                }
                if (wrapRotation) {
                    val key = Triple(buffer.width, buffer.height, targetRotation)
                    if (lastRotationKey.get() != key) {
                        lastRotationKey.set(key)
                        renderer.onFrameResolutionChanged(buffer.width, buffer.height, targetRotation)
                    }
                }
                val wrapped = if (targetRotation == baseRotation) {
                    frame
                } else {
                    VideoFrame(buffer, targetRotation, frame.timestampNs)
                }
                // Single sink: the renderer releases the frame after handing it to EGL.
                renderer.onFrame(wrapped)
            }
        }
        track.addSink(sink)
        onDispose {
            track.removeSink(sink)
            renderer.release()
        }
    }
    val currentOnCursorMove = rememberUpdatedState(onCursorMove)
    val currentCursor = rememberUpdatedState(cursor)
    val currentOnTouchpadCursor = rememberUpdatedState(onTouchpadCursor)
    val cursorBitmap = remember(cursorShape) { cursorShape?.bitmap?.asImageBitmap() }
    val touchModifier = when {
        directTouch && session != null -> Modifier.pointerInput(session, scale, rotationDegrees) {
            fun mapPoint(x: Float, y: Float): VideoTouchPoint? {
                val (videoWidth, videoHeight) = videoSize.get()
                val mapped = VideoTouchMapper.map(
                    x = x,
                    y = y,
                    viewWidth = size.width.toFloat(),
                    viewHeight = size.height.toFloat(),
                    videoWidth = videoWidth,
                    videoHeight = videoHeight,
                    scaleMode = scale,
                ) ?: return null
                val (hx, hy) = inverseRotate(mapped.x, mapped.y, rotationDegrees)
                return VideoTouchPoint(hx, hy)
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                val ids = mutableMapOf<PointerId, Int>()
                var ended = false
                var lastSentAt = 0L
                var lastCount = 1

                fun pointId(pointerId: PointerId): Int {
                    ids[pointerId]?.let { return it }
                    var candidate = 0
                    while (ids.containsValue(candidate)) candidate++
                    ids[pointerId] = candidate
                    return candidate
                }

                fun snapshot(changes: List<androidx.compose.ui.input.pointer.PointerInputChange>): List<NativeTouchPoint> {
                    ids.keys.retainAll(changes.map { it.id }.toSet())
                    return changes.mapNotNull { change ->
                        mapPoint(change.position.x, change.position.y)?.let { point ->
                            NativeTouchPoint(pointId(change.id), point.x, point.y)
                        }
                    }
                }

                val first = snapshot(listOf(down))
                if (first.isEmpty()) {
                    session.touchNative(4, emptyList())
                    return@awaitEachGesture
                }
                session.touchNative(1, first)
                first.firstOrNull()?.let { currentOnCursorMove.value?.invoke(it.x, it.y) }
                lastSentAt = SystemClock.uptimeMillis()
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            session.touchNative(3, emptyList())
                            ended = true
                            break
                        }
                        val now = SystemClock.uptimeMillis()
                        if (now - lastSentAt >= 16 || pressed.size != lastCount) {
                            val points = snapshot(pressed)
                            if (points.isEmpty()) {
                                session.touchNative(4, emptyList())
                                ended = true
                                break
                            }
                            session.touchNative(2, points)
                            points.firstOrNull()?.let { currentOnCursorMove.value?.invoke(it.x, it.y) }
                            lastSentAt = now
                            lastCount = pressed.size
                        }
                        event.changes.forEach { it.consume() }
                    }
                } finally {
                    if (!ended) session.touchNative(4, emptyList())
                }
            }
        }

        touchpadMode && session != null -> Modifier.pointerInput(session, touchpadSensitivity) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown()
                val startAt = down.uptimeMillis
                var last = down.position
                var travel = 0f
                var twoFinger = false
                var scrollTravel = 0f
                var cursorX = currentCursor.value().first
                var cursorY = currentCursor.value().second
                fun moveCursor(delta: Offset) {
                    val (dx, dy) = rotateDelta(delta.x, delta.y, rotationDegrees)
                    cursorX = (cursorX + dx / size.width * touchpadSensitivity).coerceIn(0f, 1f)
                    cursorY = (cursorY + dy / size.height * touchpadSensitivity).coerceIn(0f, 1f)
                    session.mouseAbsolute(cursorX, cursorY)
                    currentOnTouchpadCursor.value?.invoke(cursorX, cursorY)
                }
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size >= 2) {
                        twoFinger = true
                        val delta = pressed
                            .map { it.positionChange() }
                            .reduce { a, b -> a + b } / pressed.size.toFloat()
                        scrollTravel += delta.getDistance()
                        if (delta.y != 0f) {
                            session.scroll(0, (delta.y * 2f).roundToInt())
                        }
                        event.changes.forEach { it.consume() }
                    } else {
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull { it.pressed }
                            ?: break
                        val delta = change.position - last
                        last = change.position
                        travel += delta.getDistance()
                        if (travel > touchSlop) {
                            moveCursor(delta)
                            change.consume()
                        }
                    }
                }
                when {
                    twoFinger && scrollTravel <= touchSlop &&
                        SystemClock.uptimeMillis() - startAt < 320L -> {
                        session.mouseAbsolute(cursorX, cursorY, force = true)
                        session.mouseClick(2)
                    }

                    !twoFinger && travel <= touchSlop -> {
                        session.mouseAbsolute(cursorX, cursorY, force = true)
                        session.mouseClick(1)
                    }
                }
            }
        }

        else -> Modifier
    }
    BoxWithConstraints(modifier.background(Color.Black).clipToBounds()) {
        // SurfaceViewRenderer's scaling type only affects its own measurement; Compose's
        // fillMaxSize would force it back to the container and make "fit" behave like "fill".
        // Size the surface from the frame aspect instead, and crop/letterbox with the outer box.
        val density = LocalDensity.current
        val (videoWidth, videoHeight) = frameSize
        val viewWidth = constraints.maxWidth.toFloat()
        val viewHeight = constraints.maxHeight.toFloat()
        val videoModifier = if (videoWidth > 0 && videoHeight > 0 && viewWidth > 0f && viewHeight > 0f) {
            val fit = min(viewWidth / videoWidth, viewHeight / videoHeight)
            val renderScale = when (scale) {
                "fill" -> max(viewWidth / videoWidth, viewHeight / videoHeight)
                "original" -> min(1f, fit)
                else -> fit
            }
            with(density) {
                Modifier.requiredSize(
                    width = (videoWidth * renderScale).toDp(),
                    height = (videoHeight * renderScale).toDp(),
                )
            }
        } else {
            Modifier.fillMaxSize()
        }
        AndroidView(
            factory = { renderer },
            modifier = videoModifier.align(Alignment.Center),
        )
        if ((directTouch || touchpadMode) && session != null) {
            // AndroidView/SurfaceView consumes touches before the parent Box sees them, so the
            // gesture layer must be a transparent sibling drawn above the video surface.
            Box(Modifier.matchParentSize().then(touchModifier))
        }
        if (cursorVisible) {
            val cursorPosition = currentCursor.value()
            val (vw, vh) = frameSize
            if (vw > 0 && vh > 0) {
                val widthPx = constraints.maxWidth.toFloat()
                val heightPx = constraints.maxHeight.toFloat()
                val renderScale = when (scale) {
                    "fill" -> max(widthPx / vw, heightPx / vh)
                    "original" -> min(1f, min(widthPx / vw, heightPx / vh))
                    else -> min(widthPx / vw, heightPx / vh)
                }
                val contentWidth = vw * renderScale
                val contentHeight = vh * renderScale
                val left = (widthPx - contentWidth) / 2f
                val top = (heightPx - contentHeight) / 2f
                val (shownX, shownY) = forwardRotate(cursorPosition.first, cursorPosition.second, rotationDegrees)
                val x = left + shownX * contentWidth
                val y = top + shownY * contentHeight
                if (x in 0f..widthPx && y in 0f..heightPx) {
                    // A small overlay layer. matchParentSize() here would force the video
                    // surface to be GPU-composited at panel refresh rate and caused periodic
                    // frame drops on the Duo's 120 Hz panel.
                    val shape = cursorShape
                    val bitmap = cursorBitmap
                    if (shape != null && bitmap != null) {
                        val widthDp = with(density) { shape.bitmap.width.toDp() }
                        val heightDp = with(density) { shape.bitmap.height.toDp() }
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (x - shape.hotspotX).roundToInt(),
                                        (y - shape.hotspotY).roundToInt(),
                                    )
                                }
                                .size(widthDp, heightDp),
                        )
                    } else {
                        val cursorSize = 22.dp
                        val radiusPx = with(density) { cursorSize.toPx() / 2f }
                        Box(
                            Modifier
                                .offset {
                                    IntOffset(
                                        (x - radiusPx).roundToInt(),
                                        (y - radiusPx).roundToInt(),
                                    )
                                }
                                .size(cursorSize),
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                val c = center
                                drawCircle(Color.Black.copy(alpha = 0.65f), 7.dp.toPx(), c)
                                drawCircle(Color.White, 5.dp.toPx(), c)
                                drawCircle(Color(0xFF6CCBFF), 3.dp.toPx(), c)
                            }
                        }
                    }
                }
            }
        }
        if (!firstFrame) {
            Text(
                "正在等待画面…",
                modifier = Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF7C8796),
            )
        }
    }
}

private fun inverseRotate(x: Float, y: Float, rotation: Int): Pair<Float, Float> = when (((rotation % 360) + 360) % 360) {
    90 -> y to (1f - x)
    180 -> (1f - x) to (1f - y)
    270 -> (1f - y) to x
    else -> x to y
}

private fun forwardRotate(x: Float, y: Float, rotation: Int): Pair<Float, Float> = when (((rotation % 360) + 360) % 360) {
    90 -> (1f - y) to x
    180 -> (1f - x) to (1f - y)
    270 -> y to (1f - x)
    else -> x to y
}

private fun rotateDelta(dx: Float, dy: Float, rotation: Int): Pair<Float, Float> = when (((rotation % 360) + 360) % 360) {
    90 -> dy to -dx
    180 -> -dx to -dy
    270 -> -dy to dx
    else -> dx to dy
}

private fun scalingType(scale: String): RendererCommon.ScalingType = when (scale) {
    "fill" -> RendererCommon.ScalingType.SCALE_ASPECT_FILL
    "original" -> RendererCommon.ScalingType.SCALE_ASPECT_BALANCED
    else -> RendererCommon.ScalingType.SCALE_ASPECT_FIT
}

private fun streamChip(settings: DuoSettings, member: MemberState): String {
    val effective = member.effective(settings)
    val resolution = when (effective.resolution) {
        "1280x720" -> "720p"
        else -> "1080p"
    }
    return "$resolution · ${effective.fps}"
}


private fun latencyChip(stats: StreamStats): String =
    if (stats.decodeMs > 0.0) {
        String.format(Locale.US, "%.0fms+%.0fms", stats.rttMs, stats.decodeMs)
    } else {
        String.format(Locale.US, "%.0f ms", stats.rttMs)
    }

private fun osdAlignment(position: String): Alignment = when (position) {
    "top_end" -> Alignment.TopEnd
    "bottom_start" -> Alignment.BottomStart
    "bottom_end" -> Alignment.BottomEnd
    else -> Alignment.TopStart
}

private fun osdPadding(position: String): PaddingValues = PaddingValues(
    start = if (position == "top_start" || position == "bottom_start") 14.dp else 0.dp,
    end = if (position == "top_end" || position == "bottom_end") 14.dp else 0.dp,
    top = if (position == "top_start" || position == "top_end") 12.dp else 0.dp,
    bottom = if (position == "bottom_start" || position == "bottom_end") 12.dp else 0.dp,
)

@Composable
fun StreamingVideoTop(
    track: VideoTrack,
    title: String,
    status: String?,
    stats: StreamStats,
    session: SessionController,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    osdEnabled: Boolean = true,
    osdPosition: String = "top_start",
    osdOpacity: Int = 100,
    directTouch: Boolean = false,
    touchpadMode: Boolean = false,
    cursorVisible: Boolean = false,
    cursorShape: RemoteCursorShape? = null,
    cursor: () -> Pair<Float, Float> = { 0.5f to 0.5f },
    onTouchpadCursor: ((Float, Float) -> Unit)? = null,
    touchpadSensitivity: Float = 1f,
    onRemoteCursor: ((Float, Float) -> Unit)? = null,
    viewOnly: Boolean = false,
    videoScale: String = "fit",
    rotationDegrees: Int = 0,
) {
    val colors = LocalDuoColors.current
    BackHandler(onBack = onMenu)
    Box(modifier.fillMaxSize().background(Color.Black)) {
        RemoteVideo(
            track = track,
            modifier = Modifier.fillMaxSize(),
            directTouch = directTouch,
            touchpadMode = touchpadMode,
            cursorVisible = cursorVisible,
            cursorShape = cursorShape,
            session = session,
            onCursorMove = onRemoteCursor,
            cursor = cursor,
            onTouchpadCursor = onTouchpadCursor,
            touchpadSensitivity = touchpadSensitivity,
            scale = videoScale,
            rotationDegrees = rotationDegrees,
        )
        val osdAlpha by animateFloatAsState(
            targetValue = (osdOpacity / 100f).coerceIn(0.2f, 1f),
            animationSpec = tween(LumaMotion.ValueIn),
            label = "osd-alpha",
        )
        val osdDot by animateColorAsState(
            targetValue = if (status != null) Color(0xFF6BE3A4) else Color(0xFFFFC46B),
            animationSpec = tween(LumaMotion.Select),
            label = "osd-dot",
        )
        if (osdEnabled) {
        AnimatedContent(
            targetState = osdPosition,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                fadeIn(tween(LumaMotion.ValueIn)).togetherWith(fadeOut(tween(LumaMotion.ValueOut)))
            },
            label = "osd-position",
        ) { position ->
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .align(osdAlignment(position))
                        .graphicsLayer { alpha = osdAlpha }
                        .padding(osdPadding(position))
                        .height(26.dp)
                        .clip(RoundedCornerShape(DuoRadius.pill))
                        .background(Color(0x9E080C11))
                        .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(DuoRadius.pill))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(osdDot, CircleShape),
                    )
                    Text(
                        if (stats.width > 0) {
                            String.format(
                                Locale.US,
                                "%d×%d · %.0f FPS · %s",
                                stats.width,
                                stats.height,
                                stats.fps,
                                latencyChip(stats),
                            )
                        } else {
                            title
                        },
                        style = DuoMonoStyle.copy(fontSize = 10.sp),
                        color = Color(0xC7E8EDF4),
                        maxLines = 1,
                    )
                }
            }
        }
        }
        if (viewOnly) {
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 14.dp, top = 44.dp)
                    .height(24.dp)
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .background(Color(0xFFFFC46B).copy(alpha = 0.16f))
                    .border(1.dp, Color(0xFFFFC46B).copy(alpha = 0.42f), RoundedCornerShape(DuoRadius.pill))
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "仅观看 · 不发送输入",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = Color(0xFFFFC46B),
                )
            }
        }
    }
}

@Composable
fun DualStreamingBottom(
    title: String,
    status: String?,
    stats: StreamStats,
    ui: StreamingUiState,
    settings: DuoSettings,
    member: MemberState = MemberState(),
    session: SessionController,
    onOpenFiles: () -> Unit,
    onUpdateSettings: (DuoSettings) -> Unit,
    onDisconnect: () -> Unit,
    onReconnect: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        ui.logEvent("连接建立 · ${streamChip(settings, member)}")
        ui.logEvent("输入直通已开启")
    }
    StreamToolkit(
        title = title,
        status = status,
        stats = stats,
        ui = ui,
        settings = settings,
        member = member,
        session = session,
        streamChip = streamChip(settings, member),
        showScreenInput = true,
        onOpenFiles = onOpenFiles,
        onUpdateSettings = onUpdateSettings,
        onDisconnect = onDisconnect,
        onReconnect = onReconnect,
        onCopyDiagnostics = onCopyDiagnostics,
        modifier = modifier,
    )
}

@Composable
fun SingleStreamingScreen(
    track: VideoTrack,
    title: String,
    status: String?,
    stats: StreamStats,
    ui: StreamingUiState,
    settings: DuoSettings,
    member: MemberState = MemberState(),
    session: SessionController,
    onOpenFiles: () -> Unit,
    onUpdateSettings: (DuoSettings) -> Unit,
    onDisconnect: () -> Unit,
    onReconnect: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    LaunchedEffect(Unit) {
        ui.logEvent("连接建立 · ${streamChip(settings, member)}")
        ui.logEvent("输入直通已开启")
    }
    BackHandler {
        if (ui.localMenu) {
            ui.localMenu = false
        } else if (ui.streamSettingsOpen) {
            ui.streamSettingsOpen = false
        } else {
            ui.localMenu = true
            ui.drawerExpanded = true
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        LaunchedEffect(maxWidth) {
            ui.drawerFraction = if (maxWidth < 700.dp) 0.86f else 0.74f
        }
        RemoteVideo(
            track = track,
            modifier = Modifier.fillMaxSize(),
            directTouch = ui.screenInput == ScreenInputMode.TOUCH,
            touchpadMode = ui.screenInput == ScreenInputMode.TOUCHPAD,
            cursorVisible = false,
            cursorShape = session.cursorShape,
            session = session,
            cursor = { ui.cursorX to ui.cursorY },
            onCursorMove = ui::moveCursorTo,
            onTouchpadCursor = ui::moveCursorTo,
            touchpadSensitivity = settings.touchpadSensitivity,
            scale = settings.videoScale,
            rotationDegrees = com.sour.duoremote.data.localVideoRotation(settings.screenOrientation),
        )
        AnimatedVisibility(
            visible = ui.drawerExpanded,
            enter = fadeIn(tween(LumaMotion.PageIn)) +
                slideInVertically(tween(LumaMotion.PageIn)) { it / 6 },
            exit = fadeOut(tween(LumaMotion.PageOut)) +
                slideOutVertically(tween(LumaMotion.PageOut)) { it / 6 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val fraction = ui.drawerFraction.coerceIn(0.30f, 0.90f)
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(maxHeight * fraction)
                    .clip(RoundedCornerShape(topStart = DuoRadius.xl, topEnd = DuoRadius.xl))
                    .background(colors.surface1)
                    .border(
                        1.dp,
                        colors.outlineStrong,
                        RoundedCornerShape(topStart = DuoRadius.xl, topEnd = DuoRadius.xl),
                    ),
            ) {
                Row(
                    Modifier.fillMaxWidth().height(16.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .padding(top = 5.dp)
                            .width(34.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.outlineStrong)
                            .clickable { ui.drawerExpanded = false },
                    )
                }
                StreamToolkit(
                    title = title,
                    status = status,
                    stats = stats,
                    ui = ui,
                    settings = settings,
                    member = member,
                    session = session,
                    streamChip = streamChip(settings, member),
                    showScreenInput = true,
                    onOpenFiles = onOpenFiles,
                    onUpdateSettings = onUpdateSettings,
                    onDisconnect = onDisconnect,
                    onReconnect = onReconnect,
                    onCopyDiagnostics = onCopyDiagnostics,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        AnimatedVisibility(
            visible = !ui.drawerExpanded,
            enter = fadeIn(tween(LumaMotion.ValueIn)),
            exit = fadeOut(tween(LumaMotion.ValueOut)),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            Row(
                Modifier
                    // Keep clear of the system gesture strip; taps at the very bottom edge are
                    // swallowed by the OS on the Duo's lower screen.
                    .padding(end = 14.dp, bottom = 32.dp)
                    .clip(RoundedCornerShape(DuoRadius.lg))
                    .background(Color(0xCC0B0D10))
                    .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.lg))
                    .clickable {
                        ui.drawerExpanded = true
                        ui.localMenu = false
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.KeyboardArrowUp, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                Text("工具箱", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
            }
        }
        val osdAlphaSingle by animateFloatAsState(
            targetValue = (settings.osdOpacity / 100f).coerceIn(0.2f, 1f),
            animationSpec = tween(LumaMotion.ValueIn),
            label = "osd-alpha-single",
        )
        val osdDotSingle by animateColorAsState(
            targetValue = if (status != null) Color(0xFF6BE3A4) else Color(0xFFFFC46B),
            animationSpec = tween(LumaMotion.Select),
            label = "osd-dot-single",
        )
        if (settings.osdEnabled) {
        AnimatedContent(
            targetState = settings.osdPosition,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                fadeIn(tween(LumaMotion.ValueIn)).togetherWith(fadeOut(tween(LumaMotion.ValueOut)))
            },
            label = "osd-position-single",
        ) { position ->
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .align(osdAlignment(position))
                        .graphicsLayer { alpha = osdAlphaSingle }
                        .padding(osdPadding(position))
                        .height(26.dp)
                        .clip(RoundedCornerShape(DuoRadius.pill))
                        .background(Color(0x9E080C11))
                        .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(DuoRadius.pill))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(osdDotSingle, CircleShape),
                    )
                    Text(
                        if (stats.width > 0) {
                            String.format(
                                Locale.US,
                                "%d×%d · %.0f FPS · %s",
                                stats.width,
                                stats.height,
                                stats.fps,
                                latencyChip(stats),
                            )
                        } else {
                            title
                        },
                        style = DuoMonoStyle.copy(fontSize = 10.sp),
                        color = Color(0xC7E8EDF4),
                        maxLines = 1,
                    )
                }
            }
        }
        }
        if (settings.viewOnly) {
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 14.dp, top = 44.dp)
                    .height(24.dp)
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .background(Color(0xFFFFC46B).copy(alpha = 0.16f))
                    .border(1.dp, Color(0xFFFFC46B).copy(alpha = 0.42f), RoundedCornerShape(DuoRadius.pill))
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "仅观看 · 不发送输入",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = Color(0xFFFFC46B),
                )
            }
        }
    }
}
