package com.pvz2tool.domain

import com.pvz2tool.data.entity.PlantColor

/** 攻略小节：植物碎片引用植物正式名；装扮引用装扮 id，与主页共用拥有状态。 */
sealed interface GuideSection {
    val title: String
    val count: Int

    /** 植物碎片：只记植物正式名，品质与进度都从卡片库取。 */
    data class Plants(
        override val title: String,
        val plants: List<String>
    ) : GuideSection {
        override val count: Int get() = plants.size
    }

    /** 装扮：只记被引用的装扮（每株可能只引用其中几件）。 */
    data class Costumes(
        override val title: String,
        val plants: List<CostumePlant>
    ) : GuideSection {
        override val count: Int get() = plants.sumOf { it.costumes.size }
    }
}

/** 一篇攻略（如「转基因」「碎片挑战」），内容为静态资料，打包在 assets。 */
data class Guide(
    val id: String,
    val title: String,
    val sections: List<GuideSection>
)

/** 植物碎片小节的展示分组：状态 → 颜色 → 植物。 */
data class GuideStatusGroup(
    val section: DisplaySection,
    val colors: List<CardColorGroup>,
    /** 已完成小节整段调暗。 */
    val dimmed: Boolean
) {
    val count: Int get() = colors.sumOf { it.cards.size }
}

/** 小节的实际展示内容：植物碎片按状态分组，装扮按未完成/已完成分组。 */
sealed interface GuideDisplaySection {
    val title: String
    val count: Int

    data class Plants(
        override val title: String,
        val statuses: List<GuideStatusGroup>
    ) : GuideDisplaySection {
        override val count: Int get() = statuses.sumOf { it.count }
    }

    data class Costumes(
        override val title: String,
        val groups: List<CostumeGroup>
    ) : GuideDisplaySection {
        override val count: Int get() = groups.sumOf { it.costumeCount }
    }
}

/** 攻略页折叠 id：默认全部折叠，展开状态只在内存里。 */
object GuideIds {

    fun blockId(guideId: String): String = "guide-block-$guideId"

    fun sectionId(guideId: String, sectionIndex: Int): String =
        "guide-section-$guideId-$sectionIndex"

    fun statusId(guideId: String, sectionIndex: Int, section: DisplaySection): String =
        "guide-status-$guideId-$sectionIndex-${section.name}"

    fun colorId(
        guideId: String,
        sectionIndex: Int,
        section: DisplaySection,
        color: PlantColor
    ): String =
        "guide-color-$guideId-$sectionIndex-${section.name}-${color.name}"

    fun costumeGroupId(guideId: String, sectionIndex: Int, completed: Boolean): String =
        "guide-costume-group-$guideId-$sectionIndex-${if (completed) "done" else "todo"}"

    fun costumeColorId(
        guideId: String,
        sectionIndex: Int,
        completed: Boolean,
        color: PlantColor
    ): String =
        "guide-costume-color-$guideId-$sectionIndex-${if (completed) "done" else "todo"}-${color.name}"
}
