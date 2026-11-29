package com.pvz2tool.data.repo

import android.content.Context
import com.pvz2tool.data.entity.PlantColor
import com.pvz2tool.domain.CostumePlant
import com.pvz2tool.domain.Guide
import com.pvz2tool.domain.GuideSection
import com.pvz2tool.domain.costumeId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 攻略静态资料：打包在 assets 的 preload_guides.json。
 * 植物按正式名引用卡片库，装扮按 id 引用装扮目录（目录缺失时按 id 里的植物名回退），
 * 与主页统计共用同一份「已拥有」状态。
 */
class GuideRepository(
    private val context: Context,
    private val costumeRepository: CostumeRepository
) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun loadGuides(): List<Guide> = withContext(Dispatchers.IO) {
        val plantColor = loadPlantColors()
        val costumeColor = costumeRepository.loadCatalog()
            .flatMap { plant -> plant.costumes.map { costumeId(plant.plant, it) to plant.color } }
            .toMap()
        val text = context.assets.open("preload_guides.json")
            .bufferedReader()
            .use { it.readText() }
        json.decodeFromString<List<GuideDto>>(text).map { dto ->
            Guide(
                id = dto.id,
                title = dto.title,
                sections = dto.sections.mapNotNull { section ->
                    when {
                        section.costumes.isNotEmpty() -> GuideSection.Costumes(
                            title = section.title,
                            plants = resolveCostumes(section.costumes, costumeColor, plantColor)
                        ).takeIf { it.plants.isNotEmpty() }

                        section.plants.isNotEmpty() -> GuideSection.Plants(
                            title = section.title,
                            plants = section.plants.filter { it in plantColor }
                        ).takeIf { it.plants.isNotEmpty() }

                        else -> null
                    }
                }
            )
        }
    }

    private fun loadPlantColors(): Map<String, PlantColor> {
        val text = context.assets.open("preload_cards.json")
            .bufferedReader()
            .use { it.readText() }
        return json.decodeFromString<List<CardColorDto>>(text).mapNotNull { dto ->
            val color = runCatching { PlantColor.valueOf(dto.color) }.getOrNull()
                ?: return@mapNotNull null
            dto.title to color
        }.toMap()
    }

    /** 把装扮 id 归并到植物，只保留被引用的装扮件；目录里没有的按植物品质回退。 */
    private fun resolveCostumes(
        ids: List<String>,
        costumeColor: Map<String, PlantColor>,
        plantColor: Map<String, PlantColor>
    ): List<CostumePlant> {
        val byPlant = LinkedHashMap<String, Pair<PlantColor, MutableList<String>>>()
        ids.forEach { id ->
            val parts = id.split('|', limit = 2)
            if (parts.size != 2) return@forEach
            val (plant, costume) = parts
            val color = costumeColor[id] ?: plantColor[plant] ?: return@forEach
            byPlant.getOrPut(plant) { color to mutableListOf() }.second += costume
        }
        return byPlant.map { (plant, value) ->
            CostumePlant(plant = plant, color = value.first, costumes = value.second)
        }
    }

    @Serializable
    private data class CardColorDto(
        val title: String,
        val color: String
    )

    @Serializable
    private data class GuideDto(
        val id: String,
        val title: String,
        val sections: List<GuideSectionDto> = emptyList()
    )

    @Serializable
    private data class GuideSectionDto(
        val title: String,
        val plants: List<String> = emptyList(),
        val costumes: List<String> = emptyList()
    )
}
