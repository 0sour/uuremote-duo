package com.sour.duoremote.protocol.proto

/**
 * Host screen-source list: `Main { 7: ScreenSources { repeated 1: Screen, 2: current_screen_id } }`.
 *
 * The host sends this when its available capture screens change. A changing [current]
 * means the host switched the captured monitor; that reinitializes capture and shows up
 * as a multi-second video stall.
 */
data class RemoteScreen(
    val id: Int,
    val fps: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val screenType: Int = 0,
    val isPrimary: Boolean = false,
    val dpi: Int = 0,
    val displayName: String = "",
    val videoTrackIndex: Int = 0,
) {
    val isSuper: Boolean get() = screenType == 2
}

data class ScreenSources(
    val screens: List<RemoteScreen>,
    val current: Int,
) {
    val ids: List<Int> get() = screens.map { it.id }
}

object ScreenSourcesCodec {

    private const val MAIN_SCREEN_SOURCES = 7

    fun parseMain(bytes: ByteArray): ScreenSources? {
        val body = ProtoLite.findMessage(bytes, MAIN_SCREEN_SOURCES) ?: return null
        val screens = ArrayList<RemoteScreen>()
        // proto3 omits default values: current_screen_id == 0 (the primary display)
        // arrives as an absent field and must not be treated as -1.
        var current = 0
        for (field in ProtoLite.fields(body) ?: return null) {
            when {
                field.number == 1 && field.wire == 2 -> {
                    val screen = field.bytes ?: continue
                    screens += parseScreen(screen)
                }

                field.number == 2 && field.wire == 0 -> current = field.value.toInt()
            }
        }
        return ScreenSources(screens, current)
    }

    private fun parseScreen(bytes: ByteArray): RemoteScreen {
        var id = 0
        var fps = 0
        var width = 0
        var height = 0
        var screenType = 0
        var isPrimary = false
        var dpi = 0
        var displayName = ""
        var videoTrackIndex = 0
        for (field in ProtoLite.fields(bytes).orEmpty()) {
            when (field.number) {
                1 -> if (field.wire == 0) id = field.value.toInt()
                2 -> if (field.wire == 0) fps = field.value.toInt()
                4 -> if (field.wire == 2) {
                    field.bytes?.let { rect ->
                        val size = parseWinRectSize(rect)
                        width = size.first
                        height = size.second
                    }
                }

                5 -> if (field.wire == 0) screenType = field.value.toInt()
                7 -> if (field.wire == 0) isPrimary = field.value != 0L
                9 -> if (field.wire == 2) {
                    field.bytes?.let { scale ->
                        dpi = ProtoLite.fields(scale)
                            ?.firstOrNull { it.number == 1 && it.wire == 0 }
                            ?.value
                            ?.toInt()
                            ?: dpi
                    }
                }

                10 -> if (field.wire == 2) {
                    field.bytes?.let { displayName = String(it, Charsets.UTF_8) }
                }

                12 -> if (field.wire == 0) videoTrackIndex = field.value.toInt()
            }
        }
        return RemoteScreen(
            id = id,
            fps = fps,
            width = width,
            height = height,
            screenType = screenType,
            isPrimary = isPrimary,
            dpi = dpi,
            displayName = displayName,
            videoTrackIndex = videoTrackIndex,
        )
    }

    /** Only width/height (fields 3/4) are used; the other WinRect fields are ignored. */
    private fun parseWinRectSize(bytes: ByteArray): Pair<Int, Int> {
        var width = 0
        var height = 0
        for (field in ProtoLite.fields(bytes).orEmpty()) {
            when {
                field.number == 3 && field.wire == 0 -> width = field.value.toInt()
                field.number == 4 && field.wire == 0 -> height = field.value.toInt()
            }
        }
        return width to height
    }
}
