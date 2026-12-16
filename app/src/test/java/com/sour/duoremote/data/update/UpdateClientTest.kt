package com.sour.duoremote.data.update

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class UpdateClientTest {

    private lateinit var primary: MockWebServer
    private lateinit var fallback: MockWebServer

    @Before
    fun setUp() {
        primary = MockWebServer().apply { start() }
        fallback = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        primary.shutdown()
        fallback.shutdown()
    }

    private fun manifest(versionCode: Int, minSdk: Int = 26) = """
        {
          "versionCode": $versionCode,
          "versionName": "0.5.0",
          "tag": "v0.5.0",
          "downloads": [
            {"name":"cn","url":"https://duo-remote.sourden.xyz/releases/duo-remote-0.5.0-release.apk"},
            {"name":"github","url":"https://github.com/0sour/uuremote-duo/releases/download/v0.5.0/duo-remote-0.5.0-release.apk"}
          ],
          "size": 12345,
          "sha256": "${"a".repeat(64)}",
          "notes": "· 更新说明",
          "publishedAt": "2026-12-16T02:00:00Z",
          "minSdk": $minSdk,
          "channel": "beta"
        }
    """.trimIndent()

    private fun client(sdkInt: Int = 34) = UpdateClient(
        client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build(),
        manifestUrls = listOf(
            primary.url("/update-beta.json").toString(),
            fallback.url("/update-beta.json").toString(),
        ),
        versionName = "0.5.0",
        sdkInt = sdkInt,
    )

    @Test
    fun returnsNewerManifestWithExpectedHeaders() = runBlocking {
        primary.enqueue(MockResponse().setResponseCode(200).setBody(manifest(5)))

        val result = client().check(currentVersionCode = 4)

        assertTrue(result.isSuccess)
        assertEquals(5L, result.getOrNull()!!.versionCode)
        val request = primary.takeRequest()
        assertEquals("/update-beta.json", request.path)
        assertEquals("application/json", request.getHeader("Accept"))
        assertEquals("no-cache", request.getHeader("Cache-Control"))
        assertEquals("DuoRemote/0.5.0", request.getHeader("User-Agent"))
        assertEquals(0, fallback.requestCount)
    }

    @Test
    fun returnsNullWhenInstalledVersionCodeIsCurrentOrNewer() = runBlocking {
        primary.enqueue(MockResponse().setResponseCode(200).setBody(manifest(5)))

        val result = client().check(currentVersionCode = 5)

        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
    }

    @Test
    fun fallsBackToSecondSourceWhenPrimaryFails() = runBlocking {
        primary.enqueue(MockResponse().setResponseCode(500))
        fallback.enqueue(MockResponse().setResponseCode(200).setBody(manifest(6)))

        val result = client().check(currentVersionCode = 4)

        assertTrue(result.isSuccess)
        assertEquals(6L, result.getOrNull()!!.versionCode)
        assertEquals(1, primary.requestCount)
        assertEquals(1, fallback.requestCount)
    }

    @Test
    fun fallsBackWhenPrimaryManifestIsInvalid() = runBlocking {
        primary.enqueue(MockResponse().setResponseCode(200).setBody("""{"versionCode": 6}"""))
        fallback.enqueue(MockResponse().setResponseCode(200).setBody(manifest(6)))

        val result = client().check(currentVersionCode = 4)

        assertTrue(result.isSuccess)
        assertEquals(6L, result.getOrNull()!!.versionCode)
        assertEquals(1, fallback.requestCount)
    }

    @Test
    fun rejectsTooOldDeviceWithoutTryingFallback() = runBlocking {
        primary.enqueue(MockResponse().setResponseCode(200).setBody(manifest(6, minSdk = 34)))

        val result = client(sdkInt = 26).check(currentVersionCode = 4)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("系统版本过低"))
        assertEquals(0, fallback.requestCount)
    }

    @Test
    fun reportsFailureWhenBothSourcesFail() = runBlocking {
        primary.enqueue(MockResponse().setResponseCode(500))
        fallback.enqueue(MockResponse().setResponseCode(404))

        val result = client().check(currentVersionCode = 4)

        assertTrue(result.isFailure)
        assertEquals(1, primary.requestCount)
        assertEquals(1, fallback.requestCount)
    }
}
