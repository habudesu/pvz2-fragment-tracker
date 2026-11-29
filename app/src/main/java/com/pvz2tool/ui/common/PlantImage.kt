package com.pvz2tool.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.transition.CrossfadeTransition
import com.pvz2tool.data.preload.bundledBitmaps

/** 卡片图片统一圆角，提到文件顶层避免每张卡每次重组都 new 一个 shape。 */
private val CardImageShape = RoundedCornerShape(10.dp)

/**
 * 卡片图片（参考文档 §13）。
 * - 尺寸完全由调用方的 modifier 决定（网格卡片撑满图片区，装扮行 52dp）。
 * - 打包在 assets 里的本地图直接用启动时预解码的位图绘制，滚动时不再走 Coil 异步请求；
 *   自定义卡片的 http 地址仍走 Coil 网络加载。
 * - 本地图还没解码完成时显示纯色占位，避免列表高度跳动；
 *   无 URL 时显示灰底方块，中间放标题首字。
 * - contentScale 默认裁切填满；网格卡片传 Fit 保证整张图完整可见。
 */
@Composable
fun PlantImage(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val shape = CardImageShape
    val isNetwork = url?.startsWith("http", ignoreCase = true) == true
    // 本地图取预解码结果；没解出来之前是 null
    val localBitmap = if (!url.isNullOrBlank() && !isNetwork) bundledBitmaps[url] else null

    when {
        url.isNullOrBlank() -> InitialPlaceholder(title, shape, modifier)

        // 本地图还没解码完成：先用纯色占位，避免列表高度跳动
        localBitmap == null && !isNetwork ->
            Box(modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant))

        localBitmap != null -> Image(
            bitmap = localBitmap,
            contentDescription = title,
            contentScale = contentScale,
            modifier = modifier.clip(shape)
        )

        else -> {
            // 只有自定义的网络地址才走 Coil
            val context = LocalContext.current
            val request = remember(url) {
                ImageRequest.Builder(context)
                    .data(url)
                    .transitionFactory(CrossfadeTransition.Factory(180))
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = contentScale,
                modifier = modifier.clip(shape)
            )
        }
    }
}

/** 无图时的占位：灰底方块 + 标题首字。 */
@Composable
private fun InitialPlaceholder(title: String, shape: Shape, modifier: Modifier) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title.firstOrNull()?.toString() ?: "?",
            style = MaterialTheme.typography.headlineSmall
        )
    }
}
