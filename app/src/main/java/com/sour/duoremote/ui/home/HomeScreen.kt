package com.sour.duoremote.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sour.duoremote.R

data class DemoDevice(
    val id: String,
    val name: String,
    val os: String,
    val online: Boolean,
    val version: String = "",
    val shared: Boolean = false,
)

val EmptyDevice = DemoDevice("", "还没有设备", "—", false)

val DemoDevices = listOf(
    DemoDevice("desktop", "客厅台式机", "Windows 11", true, "4.46.0"),
    DemoDevice("mac", "MacBook Pro", "macOS 15", true, "4.46.0"),
    DemoDevice("living", "客厅 mini PC", "Windows 11", false, "4.46.0"),
    DemoDevice("bedroom", "卧室笔记本", "Windows 10", true, "4.46.0"),
)

/** Black host used by the top Activity while the whole UI lives on the bottom panel. */
@Composable
fun BlackHost(modifier: Modifier = Modifier) {
    val colors = com.sour.duoremote.ui.theme.LocalDuoColors.current
    Box(modifier.fillMaxSize().background(colors.bg))
}

@Composable
internal fun DuoBrandMark(size: Dp = 22.dp) {
    Image(
        painter = painterResource(R.drawable.ic_brand_icon),
        contentDescription = "DuoRemote",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.27f)),
    )
}
