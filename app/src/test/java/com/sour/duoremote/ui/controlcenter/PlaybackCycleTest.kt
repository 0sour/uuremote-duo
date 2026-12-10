package com.sour.duoremote.ui.controlcenter

import com.sour.duoremote.data.MemberState
import com.sour.duoremote.data.MemberTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackCycleTest {

    private val fpsValues = listOf(30, 60, 90, 144)
    private val qualityValues = listOf("smooth", "standard", "hd", "bluray")
    private val bitrateValues = listOf(0, 20, 50, 100, 200, 500)
    private val free = MemberState(tier = MemberTier.FREE, known = true)
    private val vip = MemberState(tier = MemberTier.VIP, known = true)

    private fun freeFps() = cyclePlaybackValue(30, fpsValues, 1, true) { free.allowsFps(it) }

    @Test
    fun freeUpwardStopsAtFirstVipStep() {
        val fps = freeFps()
        assertTrue(fps.locked)
        assertNull(fps.value)

        val quality = cyclePlaybackValue("hd", qualityValues, 1, true) {
            free.allowsQuality(it)
        }
        assertTrue(quality.locked)

        val bitrate = cyclePlaybackValue(0, bitrateValues, 1, true) {
            free.allowsBitrate(it)
        }
        assertTrue(bitrate.locked)
    }

    @Test
    fun freeDownwardSkipsLockedValues() {
        assertEquals(30, cyclePlaybackValue(144, fpsValues, -1, true) { free.allowsFps(it) }.value)
        assertEquals(
            "hd",
            cyclePlaybackValue("bluray", qualityValues, -1, true) { free.allowsQuality(it) }.value,
        )
        assertEquals(
            0,
            cyclePlaybackValue(500, bitrateValues, -1, true) { free.allowsBitrate(it) }.value,
        )
    }

    @Test
    fun vipAndUnknownTierDoNotRestrict() {
        assertEquals(60, cyclePlaybackValue(30, fpsValues, 1, false) { vip.allowsFps(it) }.value)
        assertEquals(144, cyclePlaybackValue(90, fpsValues, 1, false) { vip.allowsFps(it) }.value)
        assertEquals(20, cyclePlaybackValue(0, bitrateValues, 1, false) { vip.allowsBitrate(it) }.value)

        // Legacy user-info has known=false; the caller passes restricted=false.
        val unknown = MemberState()
        assertFalse(unknown.known)
    }

    @Test
    fun unrestrictedCycleWrapsAround() {
        assertEquals(30, cyclePlaybackValue(144, fpsValues, 1, false) { true }.value)
        assertEquals(144, cyclePlaybackValue(30, fpsValues, -1, false) { true }.value)
    }
}
