package com.pvz2tool.ui.guides

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pvz2tool.data.entity.FifthTierStatus
import com.pvz2tool.data.entity.PlantCardEntity
import com.pvz2tool.domain.DisplaySection
import com.pvz2tool.domain.GuideDisplaySection
import com.pvz2tool.domain.GuideIds
import com.pvz2tool.domain.PlantCardUi
import com.pvz2tool.domain.costumeId
import com.pvz2tool.ui.common.CardEditorDialog
import com.pvz2tool.ui.common.EditProgressDialog
import com.pvz2tool.ui.common.LocalWideLayout
import com.pvz2tool.ui.home.ColorHeader
import com.pvz2tool.ui.home.GroupHeader
import com.pvz2tool.ui.home.PanelHeader
import com.pvz2tool.ui.home.PlantCardTile
import kotlinx.coroutines.launch

/** 折叠位移规格与主页一致：短 tween，避免大段内容重排时抖动。 */
private val CollapsePlacementSpec = tween<IntOffset>(
    durationMillis = 180,
    easing = FastOutSlowInEasing
)

/** 折叠位移动画；disabled 时返回空 modifier，用来判断动画节点的开销。 */
private fun LazyGridItemScope.guideItemAnim(disabled: Boolean): Modifier =
    if (disabled) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = null,
            fadeOutSpec = null,
            placementSpec = CollapsePlacementSpec
        )
    }

/** 路由层：创建 ViewModel，进入页面时按当前进度重建一次全部攻略的排序。 */
@Composable
fun GuidesRoute(
    viewModel: GuidesViewModel = viewModel(factory = GuidesViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) { viewModel.refreshLayout() }

    GuidesScreen(
        state = state,
        onToggleCollapsed = viewModel::toggleCollapsed,
        onToggleCostumeOwned = viewModel::toggleCostumeOwned,
        onAddFragments = viewModel::addFragments,
        onSaveProgress = viewModel::saveProgress,
        onSaveCardInfo = viewModel::saveCardInfo,
        onRefreshLayout = viewModel::refreshLayout
    )
}

/**
 * 攻略页：三篇攻略平铺在同一页，不做二级跳转。
 * 植物碎片按主页的方格卡片展示，可加减；装扮勾选与主页统计共享。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuidesScreen(
    state: GuidesUiState,
    onToggleCollapsed: (String) -> Unit,
    onToggleCostumeOwned: (String) -> Unit,
    onAddFragments: (Long, Int) -> Unit,
    onSaveProgress: (PlantCardEntity, Int, Int) -> Unit,
    onSaveCardInfo: (PlantCardEntity, String, String?, FifthTierStatus, Int) -> Unit,
    onRefreshLayout: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // 平板/横屏：装扮项分成双列/三列；手机仍是三列格子、一行一株装扮
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isWide = LocalWideLayout.current
    // 手机上滑隐藏顶栏；平板保持静态顶栏，避免顶栏逐帧重排拖慢滚动
    val scrollBehavior = if (isWide) null else TopAppBarDefaults.enterAlwaysScrollBehavior()
    // 与主页一致：只在列表停稳时挂位移动画节点，滚动中不挂
    val gridState = rememberLazyGridState()
    val animateItems = !isWide || !gridState.isScrollInProgress
    val costumeColumns = when {
        !isWide -> 1
        screenWidthDp < 900 -> 2
        else -> 3
    }
    var editing by remember { mutableStateOf<PlantCardUi?>(null) }
    var editingInfo by remember { mutableStateOf<PlantCardUi?>(null) }

    fun open(id: String) = id in state.expandedIds

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("攻略") },
                actions = {
                    IconButton(onClick = {
                        onRefreshLayout()
                        scope.launch { snackbarHostState.showSnackbar("已按当前进度重新排序") }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新排序")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyVerticalGrid(
                // 与主页一致：卡片尺寸同手机，平板/横屏只增加列数
                columns = GridCells.Adaptive(minSize = 110.dp),
                // 滚动状态要读 isScrollInProgress，决定是否挂位移动画
                state = gridState,
                modifier = if (scrollBehavior != null) {
                    // 手机：内容可滚到顶栏下面，顶栏随滚动收起
                    Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                } else {
                    // 平板：与 1.0 一致，列表整体垫在顶栏下方，不与其重叠
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                },
                // 手机把顶栏高度作为内容内边距；平板列表已垫在顶栏下，不再重复留白
                contentPadding = PaddingValues(
                    start = 6.dp,
                    end = 6.dp,
                    top = if (scrollBehavior != null) padding.calculateTopPadding() else 0.dp,
                    bottom = 24.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.guides.forEach { ui ->
                    val blockId = GuideIds.blockId(ui.guide.id)
                    val blockCollapsed = !open(blockId)
                    item(
                        key = blockId,
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "header"
                    ) {
                        PanelHeader(
                            title = ui.guide.title,
                            countText = guideCountText(ui),
                            collapsed = blockCollapsed,
                            onToggle = { onToggleCollapsed(blockId) },
                            modifier = guideItemAnim(!animateItems)
                        )
                    }
                    if (blockCollapsed) return@forEach

                    ui.sections.forEachIndexed { index, section ->
                        val sectionId = GuideIds.sectionId(ui.guide.id, index)
                        val sectionCollapsed = !open(sectionId)
                        item(
                            key = sectionId,
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "header"
                        ) {
                            GroupHeader(
                                title = section.title,
                                countText = when (section) {
                                    is GuideDisplaySection.Plants -> "${section.count} 张"
                                    is GuideDisplaySection.Costumes -> "${section.count} 件"
                                },
                                collapsed = sectionCollapsed,
                                onToggle = { onToggleCollapsed(sectionId) },
                                modifier = guideItemAnim(!animateItems)
                            )
                        }
                        if (sectionCollapsed) return@forEachIndexed

                        when (section) {
                            is GuideDisplaySection.Plants -> section.statuses.forEach { status ->
                                val statusId =
                                    GuideIds.statusId(ui.guide.id, index, status.section)
                                val statusCollapsed = !open(statusId)
                                item(
                                    key = statusId,
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "header"
                                ) {
                                    GroupHeader(
                                        title = displaySectionTitle(status.section),
                                        countText = "${status.count} 张",
                                        collapsed = statusCollapsed,
                                        onToggle = { onToggleCollapsed(statusId) },
                                        startPadding = 22.dp,
                                        modifier = guideItemAnim(!animateItems)
                                    )
                                }
                                if (statusCollapsed) return@forEach

                                status.colors.forEach { colorGroup ->
                                    val colorId = GuideIds.colorId(
                                        ui.guide.id, index, status.section, colorGroup.color
                                    )
                                    val colorCollapsed = !open(colorId)
                                    item(
                                        key = colorId,
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "header"
                                    ) {
                                        ColorHeader(
                                            color = colorGroup.color,
                                            count = colorGroup.cards.size,
                                            collapsed = colorCollapsed,
                                            onToggle = { onToggleCollapsed(colorId) },
                                            startPadding = 34.dp,
                                            modifier = guideItemAnim(!animateItems)
                                        )
                                    }
                                    if (!colorCollapsed) {
                                        items(
                                            items = colorGroup.cards,
                                            key = { "guide-card-${ui.guide.id}-${it.entity.id}" },
                                            contentType = { "card" }
                                        ) { card ->
                                            // 平板上卡片多，去掉每张卡的位移动画节点
                                            Box(guideItemAnim(!animateItems)) {
                                                PlantCardTile(
                                                    card = card,
                                                    dimmed = status.dimmed,
                                                    onAdd = { delta ->
                                                        onAddFragments(card.entity.id, delta)
                                                    },
                                                    onEdit = { editing = card },
                                                    onEditInfo = { editingInfo = card },
                                                    animateCount = !isWide
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            is GuideDisplaySection.Costumes -> section.groups.forEach { group ->
                                val groupId = GuideIds.costumeGroupId(
                                    ui.guide.id, index, group.completed
                                )
                                val groupCollapsed = !open(groupId)
                                item(
                                    key = groupId,
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "header"
                                ) {
                                    CostumeGroupHeader(
                                        completed = group.completed,
                                        plantCount = group.plantCount,
                                        costumeCount = group.costumeCount,
                                        collapsed = groupCollapsed,
                                        onToggle = { onToggleCollapsed(groupId) },
                                        startPadding = 22.dp,
                                        modifier = guideItemAnim(!animateItems)
                                    )
                                }
                                if (groupCollapsed) return@forEach

                                group.colors.forEach { colorGroup ->
                                    val colorId = GuideIds.costumeColorId(
                                        ui.guide.id, index, group.completed, colorGroup.color
                                    )
                                    val colorCollapsed = !open(colorId)
                                    val total = colorGroup.plants.sumOf { it.costumes.size }
                                    val owned = colorGroup.plants.sumOf { plant ->
                                        plant.costumes.count {
                                            costumeId(plant.plant, it) in state.costumeOwnedIds
                                        }
                                    }
                                    item(
                                        key = colorId,
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "header"
                                    ) {
                                        CostumeColorHeader(
                                            color = colorGroup.color,
                                            owned = owned,
                                            total = total,
                                            collapsed = colorCollapsed,
                                            onToggle = { onToggleCollapsed(colorId) },
                                            startPadding = 34.dp,
                                            modifier = guideItemAnim(!animateItems)
                                        )
                                    }
                                    if (!colorCollapsed) {
                                        // 按可用宽度把装扮项分组：手机一行一株，平板双列/三列。
                                        // 每组的列数固定，右端不会因为余数留一大片空白
                                        colorGroup.plants
                                            .chunked(costumeColumns)
                                            .forEachIndexed { rowIndex, rowPlants ->
                                                item(
                                                    key = "guide-costume-row-${ui.guide.id}-$index-" +
                                                        "${group.completed}-" +
                                                        "${colorGroup.color.name}-$rowIndex",
                                                    span = { GridItemSpan(maxLineSpan) },
                                                    contentType = "costume-row"
                                                ) {
                                                    val placement =
                                                        guideItemAnim(!animateItems)
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .then(placement),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        rowPlants.forEach { entry ->
                                                            PlantCostumeRow(
                                                                entry = entry,
                                                                imageUrl = state.plantImageUrls[entry.plant],
                                                                ownedIds = state.costumeOwnedIds,
                                                                dimmed = group.completed,
                                                                onToggleOwned = onToggleCostumeOwned,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                        }
                                                        // 最后一行不足时补空位，避免卡片被拉宽
                                                        repeat(costumeColumns - rowPlants.size) {
                                                            Spacer(Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                    }
                                }
                            }
                        }
                    }
                }
                // 底部占位：最后一行内容可以滚上来，不贴着导航栏
                item(
                    key = "bottom-spacer",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "spacer"
                ) {
                    Box(Modifier.height(88.dp))
                }
            }
        }
    }

    editing?.let { card ->
        EditProgressDialog(
            card = card,
            onDismiss = { editing = null },
            onConfirm = { tier, fragments ->
                onSaveProgress(card.entity, tier, fragments)
                editing = null
            }
        )
    }

    editingInfo?.let { card ->
        CardEditorDialog(
            initial = card.entity,
            onDismiss = { editingInfo = null },
            onSave = { title, url, status, maxTier ->
                onSaveCardInfo(card.entity, title, url, status, maxTier)
                editingInfo = null
            }
        )
    }
}

/** 攻略块头右侧计数，与主页「块头」的计数文案风格一致。 */
private fun guideCountText(ui: GuideUi): String? {
    val plants = ui.plantCount
    val costumes = ui.costumeCount
    return when {
        plants > 0 && costumes > 0 -> "$plants 张 · $costumes 件"
        plants > 0 -> "$plants 张"
        costumes > 0 -> "$costumes 件"
        else -> null
    }
}

private fun displaySectionTitle(section: DisplaySection): String = when (section) {
    DisplaySection.IN_PROGRESS -> "进行中"
    DisplaySection.PENDING_MAX -> "已满待五阶"
    DisplaySection.COMPLETED -> "已完成"
}
