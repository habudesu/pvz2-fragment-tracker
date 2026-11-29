package com.pvz2tool.ui.common

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color

/**
 * 「已完成」弱化：在内容之上蒙一层半透明背景色。
 * 数学上等价于把整块内容放进 alpha 图层（按比例向背景混合），
 * 但不需要离屏图层——宽屏一屏几十张卡时，每张卡一层离屏都是额外开销。
 */
fun Modifier.dimOverlay(enabled: Boolean, scrim: Color): Modifier =
    if (!enabled) {
        this
    } else {
        drawWithContent {
            drawContent()
            drawRect(scrim.copy(alpha = 0.45f))
        }
    }
