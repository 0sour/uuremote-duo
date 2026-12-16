package com.sour.duoremote.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateModelsTest {

    private val sha = "a".repeat(64)

    private fun manifest(
        versionCode: Int = 5,
        downloads: String = """[
            {"name":"cn","url":"https://duo-remote.sourden.xyz/releases/duo-remote-0.5.0-release.apk"},
            {"name":"github","url":"https://github.com/0sour/uuremote-duo/releases/download/v0.5.0/duo-remote-0.5.0-release.apk"}
        ]""",
        size: Long = 12_345_678L,
        sha256: String = sha,
    ) = """
        {
          "versionCode": $versionCode,
          "versionName": "0.5.0",
          "tag": "v0.5.0",
          "downloads": $downloads,
          "size": $size,
          "sha256": "$sha256",
          "notes": "· 第一条\n· 第二条",
          "publishedAt": "2026-12-16T02:00:00Z",
          "minSdk": 26,
          "channel": "beta"
        }
    """.trimIndent()

    @Test
    fun parsesValidManifest() {
        val info = UpdateManifestParser.parse(manifest())
        assertNotNull(info)
        assertEquals(5L, info!!.versionCode)
        assertEquals("0.5.0", info.versionName)
        assertEquals("v0.5.0", info.tag)
        assertEquals(2, info.downloads.size)
        assertEquals(12_345_678L, info.size)
        assertEquals(sha, info.sha256)
        assertTrue(info.notes.startsWith("· 第一条"))
        assertEquals("2026-12-16T02:00:00Z", info.publishedAt)
        assertEquals(26, info.minSdk)
        assertEquals("beta", info.channel)
        assertTrue(info.isNewerThan(4))
        assertFalse(info.isNewerThan(5))
    }

    @Test
    fun rejectsMissingOrInvalidVersionCode() {
        assertNull(UpdateManifestParser.parse("""{"size":1}"""))
        assertNull(UpdateManifestParser.parse(manifest(versionCode = 0)))
        assertNull(UpdateManifestParser.parse(manifest(versionCode = -1)))
    }

    @Test
    fun rejectsMissingOrNonHttpsDownloads() {
        assertNull(UpdateManifestParser.parse(manifest(downloads = "[]")))
        assertNull(
            UpdateManifestParser.parse(
                manifest(downloads = """[{"name":"cn","url":"http://duo-remote.sourden.xyz/a.apk"}]"""),
            ),
        )
        assertNull(
            UpdateManifestParser.parse(
                manifest(downloads = """[{"name":"cn","url":"https://"}]"""),
            ),
        )
        assertNull(
            UpdateManifestParser.parse(
                manifest(downloads = """[{"name":"cn","url":"https://a b.com/a.apk"}]"""),
            ),
        )
    }

    @Test
    fun dropsInvalidDownloadRowsButKeepsValidOnes() {
        val info = UpdateManifestParser.parse(
            manifest(
                downloads = """[
                    {"name":"cn","url":"http://bad.example/a.apk"},
                    {"name":"github","url":"https://github.com/0sour/uuremote-duo/releases/download/v0.5.0/a.apk"}
                ]""",
            ),
        )
        assertNotNull(info)
        assertEquals(1, info!!.downloads.size)
        assertEquals("github", info.downloads.single().name)
        assertNull(info.downloadUrl(UpdateSource.CN))
        assertNotNull(info.downloadUrl(UpdateSource.GITHUB))
    }

    @Test
    fun rejectsInvalidSizeAndSha() {
        assertNull(UpdateManifestParser.parse(manifest(size = 0)))
        assertNull(UpdateManifestParser.parse(manifest(size = -5)))
        assertNull(UpdateManifestParser.parse(manifest(sha256 = "abc")))
        assertNull(UpdateManifestParser.parse(manifest(sha256 = "g".repeat(64))))
    }

    @Test
    fun resolvesDownloadSourcesWithoutSilentGithubFallback() {
        val info = UpdateManifestParser.parse(manifest())!!
        assertEquals(
            "https://duo-remote.sourden.xyz/releases/duo-remote-0.5.0-release.apk",
            info.downloadUrl(UpdateSource.CN),
        )
        assertEquals(
            "https://github.com/0sour/uuremote-duo/releases/download/v0.5.0/duo-remote-0.5.0-release.apk",
            info.downloadUrl(UpdateSource.GITHUB),
        )

        val mirrorOnly = UpdateManifestParser.parse(
            manifest(
                downloads = """[{"name":"mirror","url":"https://mirror.example/duo-remote.apk"}]""",
            ),
        )!!
        assertEquals("https://mirror.example/duo-remote.apk", mirrorOnly.downloadUrl(UpdateSource.CN))
        assertNull(mirrorOnly.downloadUrl(UpdateSource.GITHUB))

        val githubOnly = UpdateManifestParser.parse(
            manifest(
                downloads = """[{"name":"github","url":"https://github.com/0sour/uuremote-duo/releases/download/v0.5.0/a.apk"}]""",
            ),
        )!!
        assertNull(githubOnly.downloadUrl(UpdateSource.CN))
        assertNotNull(githubOnly.downloadUrl(UpdateSource.GITHUB))
    }
}
