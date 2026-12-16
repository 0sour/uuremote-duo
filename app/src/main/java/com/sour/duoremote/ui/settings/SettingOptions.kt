package com.sour.duoremote.ui.settings

import java.util.Locale

/**
 * Shared option sources for the global settings page and the in-stream settings drawer so
 * both surfaces always offer identical values, labels and ordering.
 */
object SettingOptions {
    val fps = listOf(30, 60, 90, 144)
    val deadzones = listOf(0.08f, 0.16f, 0.25f)
    val qualities = listOf("bluray", "hd", "standard", "smooth")
    val bitrates = listOf(0, 20, 50, 100, 200, 500)
    val scales = listOf("fit", "fill", "original")
    val sensitivities = listOf(0.6f, 0.8f, 1.0f, 1.2f, 1.5f, 2.0f, 2.5f)
    val osdPositions = listOf("top_start", "top_end", "bottom_start", "bottom_end")
    val osdOpacities = listOf(100, 80, 60, 40)
    val screenOrientations = listOf("auto", "0", "90", "180", "270")
    val resolutions = listOf("1920x1080", "1280x720")

    fun fpsLabel(value: Int): String = "$value FPS"

    fun qualityLabel(value: String): String = when (value) {
        "bluray" -> "原画"
        "smooth" -> "流畅"
        "standard" -> "清晰"
        else -> "高清"
    }

    fun bitrateLabel(value: Int): String = if (value == 0) "自动" else "$value Mbps"

    fun scaleLabel(value: String): String = when (value) {
        "fill" -> "铺满"
        "original" -> "原始"
        else -> "适应"
    }

    fun sensitivityLabel(value: Float): String =
        String.format(Locale.US, "%.1f×", value)

    fun deadzoneLabel(value: Float): String = "${(value * 100f).toInt()}%"

    fun osdPositionLabel(value: String): String = when (value) {
        "top_end" -> "右上"
        "bottom_start" -> "左下"
        "bottom_end" -> "右下"
        else -> "左上"
    }

    fun osdOpacityLabel(value: Int): String = "$value%"

    fun orientationLabel(value: String): String = when (value) {
        "0" -> "0° 原方向"
        "90" -> "90° 顺时针"
        "180" -> "180° 上下翻转"
        "270" -> "270° 顺时针"
        else -> "自动（不旋转）"
    }

    fun resolutionLabel(value: String): String = when (value) {
        "1280x720" -> "720p"
        else -> "1080p"
    }

    /** Nearest selectable index for a fractional stored value. */
    fun nearestSensitivityIndex(value: Float): Int =
        sensitivities.minByOrNull { kotlin.math.abs(it - value) }
            ?.let { sensitivities.indexOf(it) } ?: 2
}
