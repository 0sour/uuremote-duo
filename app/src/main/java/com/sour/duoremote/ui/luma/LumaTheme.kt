// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.luma

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shell tokens transplanted from LumaDuo, recoloured to the UUYC-Duo / bili-duo series.
 *
 * The layout metrics (rail 64dp, app bar 44dp, mode bar 28dp) are intentionally identical
 * to LumaDuo so the two dual-screen clients share one visual grammar. Accent stays cyan;
 * gold is reserved for membership badges.
 */
data class LumaPalette(
    val Bg: Color,
    val Surface1: Color,
    val Surface2: Color,
    val Surface3: Color,
    val Surface4: Color,
    val Outline: Color,
    val OutlineStrong: Color,
    val Text: Color,
    val Secondary: Color,
    val Tertiary: Color,
    val Disabled: Color,
    val Accent: Color,
    val OnAccent: Color,
    val AccentSoft: Color,
    val Signal: Color,
    val Success: Color,
    val Warning: Color,
    val Error: Color,
    val Vip: Color,
    val VipSoft: Color,
    val FocusRing: Color,
    val FocusHalo: Color,
    val Scrim: Color,
    val StageBg: Color,
)

val DarkLumaPalette = LumaPalette(
    Bg = Color(0xFF0B0D10),
    Surface1 = Color(0xFF15191F),
    Surface2 = Color(0xFF1C222B),
    Surface3 = Color(0xFF222932),
    Surface4 = Color(0xFF2B3440),
    Outline = Color(0xFF2E3742),
    OutlineStrong = Color(0xFF3A4552),
    Text = Color(0xFFE8EDF4),
    Secondary = Color(0xFFA7B3C2),
    Tertiary = Color(0xFF6F7C8C),
    Disabled = Color(0xFF4A4A55),
    Accent = Color(0xFF6CCBFF),
    OnAccent = Color(0xFF00243A),
    AccentSoft = Color(0x1F6CCBFF),
    Signal = Color(0xFF5ED0FF),
    Success = Color(0xFF6BE3A4),
    Warning = Color(0xFFFFC46B),
    Error = Color(0xFFFF8A80),
    Vip = Color(0xFFF2C14E),
    VipSoft = Color(0x1FF2C14E),
    FocusRing = Color(0xFFEAF6FF),
    FocusHalo = Color(0xFF0B0D10),
    Scrim = Color(0xA8000000),
    StageBg = Color(0xFF000000),
)

val LightLumaPalette = LumaPalette(
    // Soft paper-grey light palette mirroring LightDuoColors (no pure-white large surfaces).
    Bg = Color(0xFFE1E4EA),
    Surface1 = Color(0xFFECEFF3),
    Surface2 = Color(0xFFF3F4F6),
    Surface3 = Color(0xFFD9DEE6),
    Surface4 = Color(0xFFCBD2DC),
    Outline = Color(0xFFBDC5D0),
    OutlineStrong = Color(0xFFA4AEBB),
    Text = Color(0xFF1A2027),
    Secondary = Color(0xFF46515F),
    Tertiary = Color(0xFF6C7786),
    Disabled = Color(0xFF98A2AF),
    Accent = Color(0xFF0A6E9C),
    OnAccent = Color(0xFFFFFFFF),
    AccentSoft = Color(0x1F0A6E9C),
    Signal = Color(0xFF0C6C8F),
    Success = Color(0xFF0B7A50),
    Warning = Color(0xFF955700),
    Error = Color(0xFFB33128),
    Vip = Color(0xFF936000),
    VipSoft = Color(0x1F936000),
    FocusRing = Color(0xFF1A2027),
    FocusHalo = Color(0xFFECEFF3),
    Scrim = Color(0x660B0D10),
    StageBg = Color(0xFF000000),
)

val LocalLumaColors = staticCompositionLocalOf { DarkLumaPalette }

/**
 * Legacy token names used by the shell pages. They resolve through [LocalLumaColors] so every
 * page follows the selected dark/light/system theme, while video surfaces can pin themselves
 * to [DarkLumaPalette] for contrast.
 */
object LumaColors {
    val Bg: Color @Composable get() = LocalLumaColors.current.Bg
    val Surface1: Color @Composable get() = LocalLumaColors.current.Surface1
    val Surface2: Color @Composable get() = LocalLumaColors.current.Surface2
    val Surface3: Color @Composable get() = LocalLumaColors.current.Surface3
    val Surface4: Color @Composable get() = LocalLumaColors.current.Surface4
    val Outline: Color @Composable get() = LocalLumaColors.current.Outline
    val OutlineStrong: Color @Composable get() = LocalLumaColors.current.OutlineStrong
    val Text: Color @Composable get() = LocalLumaColors.current.Text
    val Secondary: Color @Composable get() = LocalLumaColors.current.Secondary
    val Tertiary: Color @Composable get() = LocalLumaColors.current.Tertiary
    val Disabled: Color @Composable get() = LocalLumaColors.current.Disabled
    val Accent: Color @Composable get() = LocalLumaColors.current.Accent
    val OnAccent: Color @Composable get() = LocalLumaColors.current.OnAccent
    val AccentSoft: Color @Composable get() = LocalLumaColors.current.AccentSoft
    val Signal: Color @Composable get() = LocalLumaColors.current.Signal
    val Success: Color @Composable get() = LocalLumaColors.current.Success
    val Warning: Color @Composable get() = LocalLumaColors.current.Warning
    val Error: Color @Composable get() = LocalLumaColors.current.Error
    val Vip: Color @Composable get() = LocalLumaColors.current.Vip
    val VipSoft: Color @Composable get() = LocalLumaColors.current.VipSoft
    val FocusRing: Color @Composable get() = LocalLumaColors.current.FocusRing
    val FocusHalo: Color @Composable get() = LocalLumaColors.current.FocusHalo
    val Scrim: Color @Composable get() = LocalLumaColors.current.Scrim
    val StageBg: Color @Composable get() = LocalLumaColors.current.StageBg
}

object LumaType {
    val display = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    )
    val titleL = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    )
    val titleM = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )
    val bodyL = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )
    val bodyM = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
    val label = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
    val caption = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
    val micro = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 9.sp,
        lineHeight = 12.sp,
    )
    val numeric = TextStyle(
        fontFamily = FontFamily.Default,
        fontFeatureSettings = "tnum",
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
}

object LumaMetrics {
    val RailWidth = 64.dp
    val AppBarHeight = 44.dp
    val ModeBarHeight = 28.dp
    val PagePadding = 12.dp
    val SectionGap = 16.dp
    val CardGap = 8.dp
    val TouchTarget = 44.dp
    val FocusStroke = 2.dp
}

object LumaShapes {
    val chip = RoundedCornerShape(6.dp)
    val control = RoundedCornerShape(8.dp)
    val card = RoundedCornerShape(10.dp)
    val panel = RoundedCornerShape(12.dp)
    val sheet = RoundedCornerShape(16.dp)
}
