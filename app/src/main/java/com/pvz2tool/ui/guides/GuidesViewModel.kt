package com.pvz2tool.ui.guides

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pvz2tool.AppContainer
import com.pvz2tool.PvzApplication
import com.pvz2tool.data.entity.FifthTierStatus
import com.pvz2tool.data.entity.PlantCardEntity
import com.pvz2tool.data.entity.PlantColor
import com.pvz2tool.domain.CardColorGroup
import com.pvz2tool.domain.CostumeGroup
import com.pvz2tool.domain.CostumeGrouping
import com.pvz2tool.domain.DisplaySection
import com.pvz2tool.domain.Guide
import com.pvz2tool.domain.GuideDisplaySection
import com.pvz2tool.domain.GuideSection
import com.pvz2tool.domain.GuideStatusGroup
import com.pvz2tool.domain.PlantCardUi
import com.pvz2tool.domain.toUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 一篇攻略及其已排好序的小节，页面直接平铺展示所有攻略。 */
data class GuideUi(
    val guide: Guide,
    val sections: List<GuideDisplaySection>
) {
    val plantCount: Int
        get() = sections.filterIsInstance<GuideDisplaySection.Plants>().sumOf { it.count }
    val costumeCount: Int
        get() = sections.filterIsInstance<GuideDisplaySection.Costumes>().sumOf { it.count }
}

/** 攻略页状态：全部攻略、共享的装扮拥有集合、展开过的表头 id。 */
data class GuidesUiState(
    val loading: Boolean = true,
    val guides: List<GuideUi> = emptyList(),
    /** 展开过的表头 id；不在集合里即折叠（默认全折叠）。 */
    val expandedIds: Set<String> = emptySet(),
    val costumeOwnedIds: Set<String> = emptySet(),
    /** 植物名 → 图片地址，装扮行左侧显示植物图片用。 */
    val plantImageUrls: Map<String, String?> = emptyMap()
)

/** 冻结的植物碎片分组：只记正式名，数值取实时卡片。 */
private data class FrozenPlantColor(val color: PlantColor, val titles: List<String>)

private data class FrozenStatus(val section: DisplaySection, val colors: List<FrozenPlantColor>)

private data class FrozenPlantSection(val title: String, val statuses: List<FrozenStatus>)

/** 一篇攻略的冻结布局：小节下标 → 冻结分组。 */
private data class FrozenGuide(
    val plantSections: Map<Int, FrozenPlantSection>,
    val costumeSections: Map<Int, List<CostumeGroup>>
)

private data class GuidesSnapshot(
    val guides: List<Guide>?,
    val expandedIds: Set<String>,
    val owned: Set<String>,
    val cards: List<PlantCardUi>
)

class GuidesViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.guideRepository
    private val cardRepository = container.cardRepository
    private val costumeRepository = container.costumeRepository

    private val catalog = MutableStateFlow<List<Guide>?>(null)

    /** init 和首次 refreshLayout 会同时要攻略：加锁保证三份 JSON 只解析一次。 */
    private val catalogLock = Mutex()

    /** 展开状态只在内存里，默认全折叠。 */
    private val expanded = MutableStateFlow<Set<String>>(emptySet())

    /** 冻结的分组与顺序；加减进度不重排，刷新排序或重新进入页面时才重建。 */
    private val layouts = MutableStateFlow<Map<String, FrozenGuide>>(emptyMap())

    init {
        viewModelScope.launch { ensureCatalog() }
    }

    /** 首次调用时读 assets 并缓存，之后直接返回。 */
    private suspend fun ensureCatalog(): List<Guide> {
        catalog.value?.let { return it }
        return catalogLock.withLock {
            catalog.value ?: repository.loadGuides().also { catalog.value = it }
        }
    }

    val uiState: StateFlow<GuidesUiState> = combine(
        catalog,
        expanded,
        costumeRepository.ownedIds,
        cardRepository.observeAll()
    ) { guides, expandedIds, owned, cards ->
        GuidesSnapshot(
            guides = guides,
            expandedIds = expandedIds,
            owned = owned,
            cards = cards.map { it.toUi() }
        )
    }.combine(layouts) { snapshot, frozen ->
        val guides = snapshot.guides.orEmpty()
        val byTitle = snapshot.cards.associateBy { it.entity.title }
        GuidesUiState(
            loading = snapshot.guides == null,
            guides = guides.map { guide ->
                GuideUi(
                    guide = guide,
                    sections = guide.sections.mapIndexedNotNull { index, section ->
                        when (section) {
                            is GuideSection.Plants -> {
                                val frozenSection = frozen[guide.id]?.plantSections?.get(index)
                                if (frozenSection != null) {
                                    resolvePlantSection(frozenSection, byTitle)
                                } else {
                                    buildPlantSection(section.title, section.plants, snapshot.cards)
                                }
                            }

                            is GuideSection.Costumes -> GuideDisplaySection.Costumes(
                                title = section.title,
                                groups = frozen[guide.id]?.costumeSections?.get(index)
                                    ?: CostumeGrouping.build(section.plants, snapshot.owned)
                            )
                        }
                    }
                )
            },
            expandedIds = snapshot.expandedIds,
            costumeOwnedIds = snapshot.owned,
            plantImageUrls = snapshot.cards.associate { it.entity.title to it.entity.imageUrl }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GuidesUiState()
    )

    /** 折叠/展开某个表头：只改内存。 */
    fun toggleCollapsed(id: String) {
        val current = expanded.value
        expanded.value = if (id in current) current - id else current + id
    }

    /** 勾选/取消某个装扮的拥有状态；不会立即重排，刷新后才归组。 */
    fun toggleCostumeOwned(id: String) {
        viewModelScope.launch { costumeRepository.toggleOwned(id) }
    }

    /** 加/减碎片：数据库层保证不小于 0。 */
    fun addFragments(cardId: Long, delta: Int) {
        viewModelScope.launch { cardRepository.addFragments(cardId, delta) }
    }

    /** 保存植物进度：写 Room，数值立即更新，分组位置保持不变。 */
    fun saveProgress(card: PlantCardEntity, tier: Int, fragments: Int) {
        viewModelScope.launch { cardRepository.updateProgress(card, tier, fragments) }
    }

    /** 编辑卡片基础信息（名称、图片、五阶状态、封顶阶数）。 */
    fun saveCardInfo(
        card: PlantCardEntity,
        title: String,
        imageUrl: String?,
        status: FifthTierStatus,
        maxTier: Int
    ) {
        viewModelScope.launch {
            cardRepository.updateCardInfo(card, title, imageUrl, status, maxTier)
        }
    }

    /** 按当前进度重建全部攻略的排序，不动展开状态。 */
    fun refreshLayout() {
        viewModelScope.launch {
            val guides = ensureCatalog()
            val cards = cardRepository.observeAll().first { it.isNotEmpty() }.map { it.toUi() }
            val owned = costumeRepository.ownedIds.first()
            layouts.value = guides.associate { guide ->
                guide.id to buildFrozenGuide(guide, cards, owned)
            }
        }
    }

    private fun buildFrozenGuide(
        guide: Guide,
        cards: List<PlantCardUi>,
        owned: Set<String>
    ): FrozenGuide {
        val plantSections = mutableMapOf<Int, FrozenPlantSection>()
        val costumeSections = mutableMapOf<Int, List<CostumeGroup>>()
        guide.sections.forEachIndexed { index, section ->
            when (section) {
                is GuideSection.Plants ->
                    plantSections[index] = freezePlantSection(section, cards)

                is GuideSection.Costumes ->
                    costumeSections[index] = CostumeGrouping.build(section.plants, owned)
            }
        }
        return FrozenGuide(plantSections, costumeSections)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PvzApplication
                GuidesViewModel(app.container)
            }
        }
    }
}

/** 状态顺序与主页一致：进行中 → 已满待五阶 → 已完成。 */
private val SECTION_ORDER = listOf(
    DisplaySection.IN_PROGRESS,
    DisplaySection.PENDING_MAX,
    DisplaySection.COMPLETED
)

private fun freezePlantSection(
    section: GuideSection.Plants,
    cards: List<PlantCardUi>
): FrozenPlantSection {
    val nameSet = section.plants.toSet()
    val matched = cards.filter { it.entity.title in nameSet }
    val statuses = SECTION_ORDER.mapNotNull { status ->
        val inStatus = matched.filter { it.section == status }
        if (inStatus.isEmpty()) return@mapNotNull null
        val colors = PlantColor.entries.mapNotNull { color ->
            val inColor = inStatus
                .filter { it.entity.color == color }
                .sortedWith(
                    compareByDescending<PlantCardUi> { it.entity.currentTier }
                        .thenBy { it.remainingFragments }
                )
            if (inColor.isEmpty()) null
            else FrozenPlantColor(color, inColor.map { it.entity.title })
        }
        if (colors.isEmpty()) null else FrozenStatus(status, colors)
    }
    return FrozenPlantSection(section.title, statuses)
}

/** 冻结布局只看顺序；阶数、碎片仍取实时值。 */
private fun resolvePlantSection(
    frozen: FrozenPlantSection,
    byTitle: Map<String, PlantCardUi>
): GuideDisplaySection.Plants {
    val statuses = frozen.statuses.mapNotNull { frozenStatus ->
        val colors = frozenStatus.colors.mapNotNull { frozenColor ->
            val cards = frozenColor.titles.mapNotNull { byTitle[it] }
            if (cards.isEmpty()) null else CardColorGroup(frozenColor.color, cards)
        }
        if (colors.isEmpty()) {
            null
        } else {
            GuideStatusGroup(
                section = frozenStatus.section,
                colors = colors,
                dimmed = frozenStatus.section == DisplaySection.COMPLETED
            )
        }
    }
    return GuideDisplaySection.Plants(frozen.title, statuses)
}

/** 首次打开还没有冻结布局时，按实时数据临时分组。 */
private fun buildPlantSection(
    title: String,
    names: List<String>,
    cards: List<PlantCardUi>
): GuideDisplaySection.Plants {
    val frozen = freezePlantSection(GuideSection.Plants(title, names), cards)
    return resolvePlantSection(frozen, cards.associateBy { it.entity.title })
}
