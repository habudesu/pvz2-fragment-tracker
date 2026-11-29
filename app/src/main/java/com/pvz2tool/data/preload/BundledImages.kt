package com.pvz2tool.data.preload

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.pvz2tool.data.dao.PlantCardDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 已解码的打包图（assets 相对路径 → 位图），卡片直接画位图，滚动时不再走 Coil 异步加载。
 * 整份替换发布而不是逐张写入：逐张写状态表会让所有正在显示图片的卡片重组一次，
 * 320 张图就是 320 轮重组；整份发布只触发一轮。
 */
var bundledBitmaps: Map<String, ImageBitmap> by mutableStateOf(emptyMap())
    private set

/**
 * 打包进 assets 的卡片图片。
 * 图片按原文件名（各不相同的 MD5）保存，网络地址能对应上就换成本地相对路径，
 * 这样老安装里的 CDN 地址和旧备份都能落到本地，不再依赖网络。
 */
class BundledImages(context: Context) {

    private val assets = context.applicationContext.assets

    private val cardFileNames: Set<String> by lazy {
        assets.list(CARD_DIR)?.toSet().orEmpty()
    }

    private val iconFileNames: Set<String> by lazy {
        assets.list(ICON_DIR)?.toSet().orEmpty()
    }

    /** 网络地址对应到打包图片时返回 "cards/xxx.webp"，否则原样返回。 */
    fun localize(url: String?): String? {
        if (url.isNullOrBlank()) return url
        if (!url.startsWith("http", ignoreCase = true)) return url
        val fileName = url.substringBefore('?').substringAfterLast('/')
        val stem = fileName.substringBeforeLast('.', fileName)
        // 打包时统一转成 webp，用去扩展名的文件名匹配
        val bundled = "$stem.webp"
        return if (bundled in cardFileNames) "$CARD_DIR/$bundled" else url
    }

    /**
     * 把数据库里仍指向 CDN 的图片地址换成打包路径；可重复执行。
     * 先读出全表、改完一次性批量写回：逐条 UPDATE 会让 Room 每改一行就整表失效一次，
     * 首页与攻略页会跟着重算整份分组。
     */
    suspend fun migrateStoredUrls(cardDao: PlantCardDao) = withContext(Dispatchers.IO) {
        val changed = cardDao.getAll().mapNotNull { card ->
            val current = card.imageUrl ?: return@mapNotNull null
            val localized = localize(current) ?: return@mapNotNull null
            if (localized == current) null else card.copy(imageUrl = localized)
        }
        if (changed.isNotEmpty()) cardDao.updateAll(changed)
    }

    /**
     * 在 IO 线程把全部打包卡片图一次性预解码进 [bundledBitmaps]。
     * 源图都是 120×120、不带透明通道的 webp：
     * - 按 RGB_565 解码，纹理内存与采样带宽减半（同屏几十张卡时这是主要开销）；
     * - 显式标记不透明，绘制时跳过 alpha 混合。
     */
    fun preloadBitmaps() {
        val decoded = HashMap<String, ImageBitmap>(cardFileNames.size + iconFileNames.size)
        for (name in cardFileNames) {
            val path = "$CARD_DIR/$name"
            val bitmap = runCatching {
                assets.open(path).use { BitmapFactory.decodeStream(it, null, opaqueDecodeOptions) }
            }.getOrNull() ?: continue
            bitmap.setHasAlpha(false)
            decoded[path] = bitmap.asImageBitmap()
        }
        // 培养液图标是透明底 PNG，按默认 ARGB 解码保留 alpha
        for (name in iconFileNames) {
            val path = "$ICON_DIR/$name"
            val bitmap = runCatching {
                assets.open(path).use { BitmapFactory.decodeStream(it) }
            }.getOrNull() ?: continue
            decoded[path] = bitmap.asImageBitmap()
        }
        if (decoded.isNotEmpty()) bundledBitmaps = decoded
    }

    companion object {
        private const val CARD_DIR = "cards"
        private const val ICON_DIR = "icons"

        /** 卡片源图都不透明，用 565 解码即可，不需要 32 位保真。 */
        private val opaqueDecodeOptions = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
    }
}
