package com.sour.duoremote.protocol.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun comparesDottedVersionsNumerically() {
        assertTrue(UpdateChecker.isNewerVersion("v0.4.1", "0.4.0"))
        assertTrue(UpdateChecker.isNewerVersion("0.5.0", "0.4.9"))
        assertTrue(UpdateChecker.isNewerVersion("1.0", "0.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("0.4.0", "0.4.0"))
        assertFalse(UpdateChecker.isNewerVersion("v0.4.0-beta", "0.4.0"))
        assertFalse(UpdateChecker.isNewerVersion("0.3.9", "0.4.0"))
    }

    @Test
    fun normalizesVersionPrefixAndSuffix() {
        assertEquals("0.4.0", UpdateChecker.normalizeVersion(" v0.4.0-beta.1 "))
        assertEquals("1.2.3", UpdateChecker.normalizeVersion("1.2.3+build"))
    }

    @Test
    fun parsesReleaseJson() {
        val info = UpdateChecker.parseRelease(
            """{"tag_name":"v0.4.1","html_url":"https://github.com/0sour/uuremote-duo/releases/tag/v0.4.1","body":"修复若干问题"}""",
        )
        assertNotNull(info)
        assertEquals("0.4.1", info!!.version)
        assertEquals("https://github.com/0sour/uuremote-duo/releases/tag/v0.4.1", info.htmlUrl)
        assertEquals("修复若干问题", info.notes)
    }
}
