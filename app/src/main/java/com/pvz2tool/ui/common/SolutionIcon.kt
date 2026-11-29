package com.pvz2tool.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.pvz2tool.data.entity.PlantColor
import com.pvz2tool.data.preload.bundledBitmaps

/** 培养液图标：打包在 assets/icons 下的透明底 PNG，按品质颜色一一对应。 */
private val SOLUTION_ICON_PATHS = mapOf(
    PlantColor.WHITE to "icons/solution_white.png",
    PlantColor.GREEN to "icons/solution_green.png",
    PlantColor.BLUE to "icons/solution_blue.png",
    PlantColor.PURPLE to "icons/solution_purple.png",
    PlantColor.ORANGE to "icons/solution_orange.png"
)

/**
 * 培养液小图标，尺寸由调用方 modifier 决定（设置页 30dp、主页 22dp）；透明底，等比完整显示。
 * 图标随卡片图一起在启动时预解码进 [bundledBitmaps]，这里直接画位图，不再走 Coil。
 */
@Composable
fun SolutionIcon(color: PlantColor, modifier: Modifier = Modifier) {
    val bitmap = bundledBitmaps[SOLUTION_ICON_PATHS.getValue(color)]
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "${color.displayName}卡培养液",
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    } else {
        // 预解码完成前的占位：尺寸由调用方 modifier 固定，透明空 Box 不会引起布局跳动
        Box(modifier)
    }
}
