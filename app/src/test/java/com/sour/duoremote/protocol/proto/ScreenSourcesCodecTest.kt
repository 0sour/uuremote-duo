package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenSourcesCodecTest {

    @Test
    fun parsesScreenFieldsAndCurrentScreen() {
        val first = ProtoWriter().apply {
            integer(1, 0L)
            integer(2, 60L)
            message(4, winRect(width = 1920, height = 1080, left = 10, top = 20))
            integer(5, 0L)
            integer(7, 1L)
            message(9, dpiScale(current = 150, recommended = 120))
            text(10, "Primary Display")
            integer(12, 2L)
        }.toByteArray()
        val second = ProtoWriter().apply { integer(1, 1L) }.toByteArray()
        val screens = ProtoWriter().apply {
            message(1, first)
            message(1, second)
            integer(2, 1L)
        }.toByteArray()
        val main = ProtoWriter().apply { message(7, screens) }.toByteArray()

        val parsed = ScreenSourcesCodec.parseMain(main)!!

        assertEquals(
            listOf(
                RemoteScreen(
                    id = 0,
                    fps = 60,
                    width = 1920,
                    height = 1080,
                    screenType = 0,
                    isPrimary = true,
                    dpi = 150,
                    displayName = "Primary Display",
                    videoTrackIndex = 2,
                ),
                RemoteScreen(id = 1),
            ),
            parsed.screens,
        )
        assertEquals(listOf(0, 1), parsed.ids)
        assertEquals(1, parsed.current)
    }

    @Test
    fun parsesSuperScreenFields() {
        val superScreen = ProtoWriter().apply {
            integer(1, 4L)
            integer(2, 90L)
            message(3, winRect(width = 1280, height = 720))
            message(4, winRect(width = 2560, height = 1600, left = 100, top = 200))
            integer(5, 2L)
            message(6, winRect(width = 2560, height = 1600))
            integer(7, 1L)
            message(9, dpiScale(current = 240, recommended = 220))
            text(10, "Super Screen")
            integer(12, 3L)
        }.toByteArray()
        val screens = ProtoWriter().apply {
            message(1, superScreen)
            integer(2, 4L)
        }.toByteArray()
        val main = ProtoWriter().apply { message(7, screens) }.toByteArray()

        val parsed = ScreenSourcesCodec.parseMain(main)!!
        val screen = parsed.screens.single()

        assertEquals(4, screen.id)
        assertEquals(90, screen.fps)
        assertEquals(2560, screen.width)
        assertEquals(1600, screen.height)
        assertEquals(2, screen.screenType)
        assertTrue(screen.isSuper)
        assertTrue(screen.isPrimary)
        assertEquals(240, screen.dpi)
        assertEquals("Super Screen", screen.displayName)
        assertEquals(3, screen.videoTrackIndex)
        assertEquals(listOf(4), parsed.ids)
        assertEquals(4, parsed.current)
    }

    @Test
    fun missingScreenFieldsUseDefaultsAndCurrentPrimaryIsZero() {
        val primary = ProtoWriter().apply { integer(1, 0L) }.toByteArray()
        val screens = ProtoWriter().apply { message(1, primary) }.toByteArray()
        val main = ProtoWriter().apply { message(7, screens) }.toByteArray()

        val parsed = ScreenSourcesCodec.parseMain(main)!!

        assertEquals(listOf(RemoteScreen(id = 0)), parsed.screens)
        // proto3 omits zero: absent current_screen_id means screen id 0, not -1.
        assertEquals(0, parsed.current)
    }

    @Test
    fun missingScreenFieldsOtherThanCurrentStillUseDefaults() {
        val screen = ProtoWriter().apply { integer(1, 7L) }.toByteArray()
        val screens = ProtoWriter().apply { message(1, screen) }.toByteArray()
        val main = ProtoWriter().apply { message(7, screens) }.toByteArray()

        val parsed = ScreenSourcesCodec.parseMain(main)!!

        assertEquals(listOf(RemoteScreen(id = 7)), parsed.screens)
        assertEquals(0, parsed.current)
    }

    @Test
    fun ignoresOtherMainFields() {
        val main = ProtoWriter().apply {
            message(8, ProtoWriter().apply { integer(1, 0L) }.toByteArray())
        }.toByteArray()

        assertNull(ScreenSourcesCodec.parseMain(main))
    }

    private fun winRect(width: Int, height: Int, left: Int = 0, top: Int = 0): ByteArray =
        ProtoWriter().apply {
            integer(1, left.toLong())
            integer(2, top.toLong())
            integer(3, width.toLong())
            integer(4, height.toLong())
        }.toByteArray()

    private fun dpiScale(current: Int, recommended: Int): ByteArray =
        ProtoWriter().apply {
            integer(1, current.toLong())
            integer(2, recommended.toLong())
        }.toByteArray()
}
