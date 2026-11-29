package com.pvz2tool.data.preload

import android.content.Context
import com.pvz2tool.data.dao.PlantCardDao
import com.pvz2tool.data.io.PlantCardDto
import com.pvz2tool.data.io.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 启动时同步 assets 里的预置卡片：
 * 首次全部灌入；之后只补库里没有的植物（新版本新增），不动已有进度。
 */
class PreloadInitializer(
    context: Context,
    private val cardDao: PlantCardDao
) {
    private val assets = context.applicationContext.assets
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun seedMissing() = withContext(Dispatchers.IO) {
        val dtos = decodeCards(readAsset("preload_cards.json"))
        if (dtos.isEmpty()) return@withContext

        val existing = cardDao.getAll()
        val titles = existing.mapTo(HashSet()) { it.title }
        val keys = existing.mapTo(HashSet()) { it.stableKey }
        val missing = dtos.filter { dto ->
            val key = dto.stableKey
            dto.title !in titles && (key == null || key !in keys)
        }
        if (missing.isNotEmpty()) {
            val now = System.currentTimeMillis()
            cardDao.insertAll(missing.map { it.toEntity(now) })
        }
    }

    private fun decodeCards(text: String): List<PlantCardDto> =
        runCatching {
            json.decodeFromString(ListSerializer(PlantCardDto.serializer()), text)
        }.getOrDefault(emptyList())

    private fun readAsset(name: String): String =
        runCatching {
            assets.open(name).bufferedReader().use { it.readText() }
        }.getOrDefault("[]")
}
