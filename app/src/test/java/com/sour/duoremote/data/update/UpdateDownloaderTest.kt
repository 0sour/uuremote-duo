package com.sour.duoremote.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateDownloaderTest {

    @Test
    fun buildsSafeVersionedApkName() {
        assertEquals("duo-remote-v0.5.0.apk", UpdateDownloader.apkFileName("v0.5.0"))
        assertEquals(
            "duo-remote-v0.5.0_beta_1.apk",
            UpdateDownloader.apkFileName("v0.5.0/beta 1"),
        )
    }

    @Test
    fun validatesExistingApkOnlyWhenSizeMatches() {
        val file = File.createTempFile("duo-remote-test", ".apk")
        try {
            file.writeBytes(ByteArray(128))
            assertTrue(UpdateDownloader.isValidApk(file, 128))
            assertFalse(UpdateDownloader.isValidApk(file, 127))
            assertFalse(UpdateDownloader.isValidApk(file, 0))
            assertFalse(UpdateDownloader.isValidApk(File(file.parentFile, "missing.apk"), 128))
        } finally {
            file.delete()
        }
    }

    @Test
    fun matchesReleaseChecksPackageAndVersionName() {
        assertTrue(
            UpdateDownloader.matchesRelease(
                "com.sour.duoremote",
                "0.5.0",
                "com.sour.duoremote",
                "v0.5.0",
            ),
        )
        assertFalse(
            UpdateDownloader.matchesRelease(
                "com.other.app",
                "0.5.0",
                "com.sour.duoremote",
                "v0.5.0",
            ),
        )
        assertFalse(
            UpdateDownloader.matchesRelease(
                "com.sour.duoremote",
                "0.4.0",
                "com.sour.duoremote",
                "v0.5.0",
            ),
        )
        assertFalse(
            UpdateDownloader.matchesRelease(null, "0.5.0", "com.sour.duoremote", "v0.5.0"),
        )
    }

    @Test
    fun acceptsOnlyNewerArchiveMatchingManifestVersionCode() {
        assertTrue(UpdateDownloader.acceptsVersionCode(5, 5, 4))
        assertFalse(UpdateDownloader.acceptsVersionCode(6, 5, 4))
        assertFalse(UpdateDownloader.acceptsVersionCode(4, 4, 4))
        assertFalse(UpdateDownloader.acceptsVersionCode(3, 3, 4))
    }
}
