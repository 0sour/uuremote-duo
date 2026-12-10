package com.sour.duoremote.protocol.api

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenMessageTest {
    @Test
    fun chineseTokenErrorsAreAuthExpiry() {
        assertTrue(UuApiClient.isTokenExpiredMessage("Token 无效或已过期"))
        assertTrue(UuApiClient.isTokenExpiredMessage("token已失效"))
        assertTrue(UuApiClient.isTokenExpiredMessage("Token 未登录"))
    }

    @Test
    fun englishTokenErrorsAreAuthExpiry() {
        assertTrue(UuApiClient.isTokenExpiredMessage("Invalid token"))
        assertTrue(UuApiClient.isTokenExpiredMessage("token expired"))
    }

    @Test
    fun unrelatedErrorsAreNotAuthExpiry() {
        assertFalse(UuApiClient.isTokenExpiredMessage("设备离线"))
        assertFalse(UuApiClient.isTokenExpiredMessage("请求过于频繁"))
        assertFalse(UuApiClient.isTokenExpiredMessage("Token 数量不足"))
    }
}
