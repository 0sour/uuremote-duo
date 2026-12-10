package com.sour.duoremote.data

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemberStateTest {

    private fun parse(json: String): MemberState =
        MemberState.parse(JsonParser.parseString(json).asJsonObject)

    @Test
    fun parsesFreeVipAndSvipTypes() {
        assertEquals(MemberTier.FREE, parse("""{"member_type":0}""").tier)
        assertEquals(MemberTier.VIP, parse("""{"member_type":1}""").tier)
        assertEquals(MemberTier.SVIP, parse("""{"member_type":2}""").tier)
    }

    @Test
    fun parsesTrialAndExpiry() {
        val state = parse(
            """{"member_type":0,"member_trial_status":1,"member_expired_at":1893456000}""",
        )
        assertEquals(MemberTrialStatus.ACTIVE, state.trial)
        assertTrue(state.isVip)
        assertEquals("试用VIP", state.label)
        assertEquals(1893456000L, state.expiresAt)
    }

    @Test
    fun unknownPayloadStaysUnfetched() {
        val state = MemberState()
        assertFalse(state.known)
        assertEquals(null, state.badgeLabel)
        assertEquals(30, state.maxFps)
    }

    @Test
    fun legacyUserInfoWithoutMemberTypeDoesNotClamp() {
        val state = parse("""{"user_id":"1","nickname":"legacy"}""")
        assertFalse(state.known)
        val saved = DuoSettings(fps = 144, quality = "bluray", bitrateMbps = 500)
        assertEquals(saved, state.effective(saved))
    }

    @Test
    fun freeTierClampsSavedVipPreferences() {
        val state = parse("""{"member_type":0}""")
        val saved = DuoSettings(fps = 144, quality = "bluray", bitrateMbps = 500)
        val effective = state.effective(saved)
        assertEquals(30, effective.fps)
        assertEquals("hd", effective.quality)
        assertEquals(0, effective.bitrateMbps)
        assertEquals(144, saved.fps)
        assertEquals("bluray", saved.quality)
        assertEquals(500, saved.bitrateMbps)
    }

    @Test
    fun vipKeepsHighQualityPreferences() {
        val state = parse("""{"member_type":1}""")
        val saved = DuoSettings(fps = 144, quality = "bluray", bitrateMbps = 500)
        assertEquals(saved, state.effective(saved))
    }
}
