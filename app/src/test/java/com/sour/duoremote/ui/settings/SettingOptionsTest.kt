package com.sour.duoremote.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingOptionsTest {

    @Test
    fun qualityOptionsIncludeOriginalAndStableLabels() {
        assertEquals(listOf("bluray", "hd", "standard", "smooth"), SettingOptions.qualities)
        assertEquals("原画", SettingOptions.qualityLabel("bluray"))
        assertEquals("高清", SettingOptions.qualityLabel("hd"))
        assertEquals("清晰", SettingOptions.qualityLabel("standard"))
        assertEquals("流畅", SettingOptions.qualityLabel("smooth"))
    }

    @Test
    fun sensitivityOptionsCoverUnifiedRange() {
        assertEquals(0.6f, SettingOptions.sensitivities.first())
        assertEquals(2.5f, SettingOptions.sensitivities.last())
        assertEquals(2, SettingOptions.nearestSensitivityIndex(1.0f))
        assertEquals(0, SettingOptions.nearestSensitivityIndex(0.5f))
        assertEquals(6, SettingOptions.nearestSensitivityIndex(3.0f))
        assertEquals("1.2×", SettingOptions.sensitivityLabel(1.2f))
    }

    @Test
    fun bitrateLabelsAndOsdOptionsMatchBothSurfaces() {
        assertEquals("自动", SettingOptions.bitrateLabel(0))
        assertEquals("500 Mbps", SettingOptions.bitrateLabel(500))
        assertEquals(listOf(100, 80, 60, 40), SettingOptions.osdOpacities)
        assertEquals(listOf("top_start", "top_end", "bottom_start", "bottom_end"), SettingOptions.osdPositions)
    }
}
