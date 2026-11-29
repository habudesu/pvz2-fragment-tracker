package com.pvz2tool.domain

import com.pvz2tool.data.entity.PlantColor

/** 转基因可出的装扮：一个植物对应一到多个装扮。 */
data class CostumePlant(
    val plant: String,
    val color: PlantColor,
    val costumes: List<String>
)

/** 装扮的稳定 id：植物名 + 装扮名（装扮名可能在不同植物间重复，必须带植物名）。 */
fun costumeId(plant: String, costume: String): String = "$plant|$costume"

/** 完成情况分组内按颜色分好的植物。 */
data class CostumeColorGroup(
    val color: PlantColor,
    val plants: List<CostumePlant>
)

/** 未完成/已完成分组，颜色顺序固定为白→绿→蓝→紫→橙。 */
data class CostumeGroup(
    val completed: Boolean,
    val colors: List<CostumeColorGroup>
) {
    val plantCount: Int get() = colors.sumOf { it.plants.size }
    val costumeCount: Int get() = colors.sumOf { group -> group.plants.sumOf { it.costumes.size } }
}

/** 转基因装扮的分组与折叠 id，与主页折叠模型共用同一套 id 规则。 */
object CostumeGrouping {

    /** 整块「转基因装扮」的折叠 id。 */
    const val HEADER_ID: String = "costume-header"

    fun groupHeaderId(completed: Boolean): String =
        "costume-group-${if (completed) "done" else "todo"}"

    fun colorHeaderId(completed: Boolean, color: PlantColor): String =
        "costume-color-${if (completed) "done" else "todo"}-${color.name}"

    /** 默认全部折叠，与植物碎片一致，由用户自己逐层展开。 */
    val DEFAULT_COLLAPSED_IDS: Set<String> = setOf(HEADER_ID) + listOf(false, true).flatMap { completed ->
        listOf(groupHeaderId(completed)) + PlantColor.entries.map { colorHeaderId(completed, it) }
    }

    /** 一株植物的所有装扮都拥有才算已完成；未完成在前，空分组不输出。 */
    fun build(plants: List<CostumePlant>, owned: Set<String>): List<CostumeGroup> {
        val (done, todo) = plants.partition { plant ->
            plant.costumes.all { costumeId(plant.plant, it) in owned }
        }
        return listOf(false to todo, true to done).mapNotNull { (completed, list) ->
            if (list.isEmpty()) return@mapNotNull null
            CostumeGroup(
                completed = completed,
                colors = PlantColor.entries.mapNotNull { color ->
                    val inColor = list.filter { it.color == color }
                    if (inColor.isEmpty()) null else CostumeColorGroup(color, inColor)
                }
            )
        }
    }
}
