// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.luma

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Shared motion for the browse shell.
 *
 * The focus ring still moves instantly: it is the "where am I" cue and must never lag behind
 * a key repeat. Only the content behind it eases in/out, so switching pages or options reads
 * as a transition instead of a redraw.
 */
object LumaMotion {
    const val PageIn = 190
    const val PageOut = 90
    const val TabIn = 170
    const val TabOut = 90
    const val ValueIn = 130
    const val ValueOut = 70
    const val Select = 160
    const val OverlayIn = 120
    const val DrawerIn = 220
    const val DrawerOut = 180
    const val LevelIn = 200
    const val LevelOut = 140
}

/**
 * Fade + tiny rise for a page that is composed by a route switch (file page, local picker).
 * Unlike [LumaPageTransition] this keeps the page mounted and only eases its first frame in,
 * so it is safe for pages that own focus and a file-only session.
 */
@Composable
fun Modifier.lumaPageEnter(key: Any? = null): Modifier {
    var started by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { started = true }
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(LumaMotion.PageIn),
        label = "page-enter",
    )
    val density = LocalDensity.current
    return graphicsLayer {
        alpha = progress
        translationY = with(density) { (12.dp * (1f - progress)).toPx() }
    }
}

/** Fade + tiny rise for page/route swaps (rail destinations, overlays inside the shell). */
@Composable
fun <T> LumaPageTransition(
    target: T,
    modifier: Modifier = Modifier,
    durationMillis: Int = LumaMotion.PageIn,
    content: @Composable AnimatedContentScope.(T) -> Unit,
) {
    AnimatedContent(
        targetState = target,
        modifier = modifier,
        transitionSpec = {
            (
                fadeIn(tween(durationMillis, delayMillis = 30)) +
                    slideInVertically(tween(durationMillis)) { it / 24 }
                ).togetherWith(
                fadeOut(tween(durationMillis / 2)),
            ).using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.Center,
        label = "luma-page",
        content = content,
    )
}

/** Directional fade/slide for tab, category and filter content. */
@Composable
fun LumaTabTransition(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedContentScope.(Int) -> Unit,
) {
    AnimatedContent(
        targetState = index,
        modifier = modifier,
        transitionSpec = {
            val direction = if (targetState >= initialState) 1 else -1
            (
                fadeIn(tween(LumaMotion.TabIn)) +
                    slideInHorizontally(tween(LumaMotion.TabIn)) { (it * 0.035f * direction).toInt() }
                ).togetherWith(
                fadeOut(tween(LumaMotion.TabOut)) +
                    slideOutHorizontally(tween(LumaMotion.TabOut)) { (it * 0.02f * -direction).toInt() },
            ).using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.TopStart,
        label = "luma-tab",
        content = content,
    )
}

/** Cross-fades value changes so left/right adjustments show direction and settle. */
@Composable
fun LumaValueText(
    value: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.CenterEnd,
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            (
                fadeIn(tween(LumaMotion.ValueIn)) +
                    slideInVertically(tween(LumaMotion.ValueIn)) { it / 3 }
                ).togetherWith(
                fadeOut(tween(LumaMotion.ValueOut)) +
                    slideOutVertically(tween(LumaMotion.ValueOut)) { -it / 3 },
            )
        },
        contentAlignment = contentAlignment,
        label = "luma-value",
    ) { text ->
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
