package com.pvz2tool.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pvz2tool.data.entity.FifthTierStatus
import com.pvz2tool.data.entity.PlantCardEntity
import com.pvz2tool.data.entity.PlantColor
import com.pvz2tool.domain.Grouping
import com.pvz2tool.domain.PlantCardUi
import com.pvz2tool.domain.SolutionSummary
import com.pvz2tool.ui.common.CardEditorDialog
import com.pvz2tool.ui.common.EditProgressDialog
import com.pvz2tool.ui.common.EmptyState
import com.pvz2tool.ui.common.LocalWideLayout
import com.pvz2tool.ui.common.SolutionIcon
import kotlinx.coroutines.launch

/**
 * 折叠/展开时的位移规格：短 tween，不用 spring。
 * 弹簧尾巴长，大段内容会在几百毫秒里不停重排，看起来一卡一卡。
 */
private val CollapsePlacementSpec = tween<IntOffset>(
    durationMillis = 180,
    easing = FastOutSlowInEasing
)

/** 折叠位移动画；disabled 时返回空 modifier，用来判断动画节点的开销。 */
private fun LazyGridItemScope.gridItemAnim(disabled: Boolean): Modifier =
    if (disabled) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = null,
            fadeOutSpec = null,
            placementSpec = CollapsePlacementSpec
        )
    }

/** 路由层：创建/持有 ViewModel，收集状态后交给无状态的 [HomeScreen]。 */
@Composable
fun HomeRoute(
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsState()

    // 每次进入主页按当前进度重建排序；页面内的加减不触发重排，避免误触
    LaunchedEffect(Unit) { viewModel.refreshLayout() }

    // 卡片回调用 remember 固定实例：方法引用每次重组都是新对象，
    // 会让强跳过失效，导致点某张卡 +/- 时其余卡片也整卡重组。
    val onAddFragments = remember(viewModel) { { id: Long, delta: Int -> viewModel.addFragments(id, delta) } }

    HomeScreen(
        state = state,
        onAddFragments = onAddFragments,
        onAddSolution = viewModel::addSolution,
        onSetSolution = viewModel::setSolution,
        onSaveProgress = viewModel::saveProgress,
        onSaveCardInfo = viewModel::saveCardInfo,
        onToggleCollapsed = viewModel::toggleCollapsed,
        onQueryChange = viewModel::setQuery,
        onRefreshLayout = viewModel::refreshLayout,
        onDismissGuide = viewModel::dismissGuide
    )
}

/**
 * 主页（参考文档 §11）：顶栏（刷新排序 + 设置）+ 分组网格 + 培养液汇总 + 编辑进度弹窗。
 * 「已完成」小节可以折叠，不再提供整段隐藏开关。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onAddFragments: (Long, Int) -> Unit,
    onAddSolution: (PlantColor, Int) -> Unit,
    onSetSolution: (PlantColor, Int) -> Unit,
    onSaveProgress: (PlantCardEntity, Int, Int) -> Unit,
    onSaveCardInfo: (PlantCardEntity, String, String?, FifthTierStatus, Int) -> Unit,
    onToggleCollapsed: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onRefreshLayout: () -> Unit,
    onDismissGuide: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val isWide = LocalWideLayout.current
    // 手机上滑隐藏顶栏；平板保持 1.0 的静态顶栏——顶栏逐帧重排在大网格上会把滚动拖卡
    val scrollBehavior = if (isWide) null else TopAppBarDefaults.enterAlwaysScrollBehavior()
    // 平板：只有列表停稳时才挂位移动画节点，滚动过程中不挂，省掉每张卡的动画开销；
    // 手机上滚动本身不重（卡片少、有顶栏回收），动画常驻
    val gridState = rememberLazyGridState()
    val animateItems = !isWide || !gridState.isScrollInProgress
    // 搜索时忽略折叠状态：默认折叠的二级小节会把搜索结果全部藏起来；
    // 「培养液」块不跟随搜索，仍按自己的折叠状态显示
    val effectiveCollapsedIds =
        if (state.query.isNotBlank()) emptySet() else state.collapsedIds
    // 只在有需求或已有数量时显示汇总块，条件只算一次
    val relevantSolutions = state.solutions.filter { it.needed > 0 || it.owned > 0 }

    // 正在编辑的卡片；非空时显示编辑进度弹窗
    var editing by remember { mutableStateOf<PlantCardUi?>(null) }
    // 正在编辑卡片基础信息
    var editingInfo by remember { mutableStateOf<PlantCardUi?>(null) }
    // 正在编辑培养液的已有数量
    var editingSolution by remember { mutableStateOf<SolutionSummary?>(null) }
    // 搜索栏是否展开；关键字本身存在 ViewModel 里
    var searchActive by remember { mutableStateOf(state.query.isNotEmpty()) }
    val searchFocus = remember { FocusRequester() }

    fun closeSearch() {
        searchActive = false
        onQueryChange("")
        keyboard?.hide()
    }

    BackHandler(enabled = searchActive) { closeSearch() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searchActive) {
                        SearchTitleField(
                            query = state.query,
                            onQueryChange = onQueryChange,
                            focusRequester = searchFocus
                        )
                    } else {
                        Text("植物碎片计数器")
                    }
                },
                navigationIcon = {
                    if (searchActive) {
                        IconButton(onClick = ::closeSearch) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "退出搜索")
                        }
                    }
                },
                actions = {
                    if (searchActive) {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "清空搜索")
                            }
                        }
                    } else {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Default.Search, contentDescription = "搜索")
                        }
                        // 手动重排：加减碎片时卡片保持原位，想归位时点这里
                        IconButton(onClick = {
                            onRefreshLayout()
                            scope.launch { snackbarHostState.showSnackbar("已按当前进度重新排序") }
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新排序")
                        }
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        when {
            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }

            state.blocks.isEmpty() -> if (state.query.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "没有找到「${state.query.trim()}」",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                EmptyState(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                )
            }

            else -> LazyVerticalGrid(
                // 卡片尺寸与手机一致：360dp 手机约 3 列，平板/横屏只增加列数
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
                state.blocks.forEach { block ->
                    val blockId = Grouping.blockId()
                    val blockCollapsed = blockId in effectiveCollapsedIds
                    item(
                        key = blockId,
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "header"
                    ) {
                        BlockHeader(
                            count = block.count,
                            collapsed = blockCollapsed,
                            onToggle = { onToggleCollapsed(blockId) },
                            modifier = gridItemAnim(!animateItems)
                        )
                    }
                    if (!blockCollapsed) {
                        block.sections.forEach { sectionGroup ->
                            val sectionId = Grouping.sectionId(sectionGroup.section)
                            val sectionCollapsed = sectionId in effectiveCollapsedIds
                            item(
                                key = sectionId,
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "header"
                            ) {
                                SectionHeader(
                                    section = sectionGroup.section,
                                    count = sectionGroup.count,
                                    collapsed = sectionCollapsed,
                                    onToggle = { onToggleCollapsed(sectionId) },
                                    modifier = gridItemAnim(!animateItems)
                                )
                            }
                            if (!sectionCollapsed) {
                                sectionGroup.colors.forEach { colorGroup ->
                                    val colorId = Grouping.colorGroupId(
                                        section = sectionGroup.section,
                                        color = colorGroup.color
                                    )
                                    val colorCollapsed = colorId in effectiveCollapsedIds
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
                                            modifier = gridItemAnim(!animateItems)
                                        )
                                    }
                                    if (!colorCollapsed) {
                                        items(
                                            items = colorGroup.cards,
                                            key = { "card-${it.entity.id}" },
                                            contentType = { "card" }
                                        ) { card ->
                                            // 平板上不挂位移动画——同屏卡片多，
                                            // 每张卡的动画节点会成为滚动时的固定开销。
                                            Box(gridItemAnim(!animateItems)) {
                                                // onAdd 捕获的是方法引用（不稳定），固定实例避免
                                                // 点某张卡 +/- 时整屏卡片都跟着重组
                                                val onAdd = remember(card.entity.id, onAddFragments) {
                                                    { delta: Int -> onAddFragments(card.entity.id, delta) }
                                                }
                                                PlantCardTile(
                                                    card = card,
                                                    dimmed = sectionGroup.dimmed,
                                                    onAdd = onAdd,
                                                    onEdit = { editing = card },
                                                    onEditInfo = { editingInfo = card },
                                                    animateCount = !isWide
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (relevantSolutions.isNotEmpty()) {
                    val solutionCollapsed = Grouping.SOLUTION_GROUP_ID in state.collapsedIds
                    item(
                        key = Grouping.SOLUTION_GROUP_ID,
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "header"
                    ) {
                        PanelHeader(
                            title = "培养液",
                            countText = null,
                            collapsed = solutionCollapsed,
                            onToggle = { onToggleCollapsed(Grouping.SOLUTION_GROUP_ID) },
                            modifier = gridItemAnim(!animateItems)
                        )
                    }
                    if (!solutionCollapsed) {
                        item(
                            key = "solution-footer",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "solution"
                        ) {
                            SolutionFooter(
                                solutions = relevantSolutions,
                                onAddOwned = onAddSolution,
                                onEditOwned = { editingSolution = it },
                                modifier = gridItemAnim(!animateItems)
                            )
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

        editingSolution?.let { summary ->
            SolutionCountDialog(
                color = summary.color,
                current = summary.owned,
                onDismiss = { editingSolution = null },
                onConfirm = { owned ->
                    onSetSolution(summary.color, owned)
                    editingSolution = null
                }
            )
        }

        if (state.showGuide) {
            AlertDialog(
                onDismissRequest = onDismissGuide,
                title = { Text("欢迎使用") },
                text = {
                    Text("填写当前阶数和已有碎片即可开始记录。首次启动会显示全部植物卡片。")
                },
                confirmButton = {
                    TextButton(onClick = onDismissGuide) { Text("开始记录") }
                },
                dismissButton = {
                    TextButton(onClick = onDismissGuide) { Text("跳过") }
                }
            )
        }
    }
}

/** 顶栏里的搜索输入：展开后自动聚焦并弹出键盘，空串时显示占位文案。 */
@Composable
private fun SearchTitleField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester
) {
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "搜索名称或拼音首字母",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                innerTextField()
            }
        }
    )
}

/** 培养液汇总内容：已有数量可加减，点数字可直接输入；需求用固定宽度对齐。 */
@Composable
private fun SolutionFooter(
    solutions: List<SolutionSummary>,
    onAddOwned: (PlantColor, Int) -> Unit,
    onEditOwned: (SolutionSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 8.dp)
    ) {
        solutions.forEach { summary ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SolutionIcon(color = summary.color, modifier = Modifier.size(26.dp))
                Text(
                    text = "${summary.color.displayName}色培养液",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "已有",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                CounterButton(
                    text = "−",
                    enabled = summary.owned > 0,
                    label = "${summary.color.displayName}色培养液减一",
                    onClick = { onAddOwned(summary.color, -1) },
                    size = 24.dp
                )
                // 数字本身可点，打开输入弹窗，避免大数量时逐个点加号
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(30.dp)
                        .clickable { onEditOwned(summary) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = summary.owned.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                CounterButton(
                    text = "+",
                    enabled = true,
                    label = "${summary.color.displayName}色培养液加一",
                    onClick = { onAddOwned(summary.color, 1) },
                    size = 24.dp
                )
                Text(
                    text = "需求",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp)
                )
                Text(
                    text = summary.needed.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .width(36.dp)
                )
            }
        }
    }
}


/** 培养液数量输入弹窗：点已有数量打开，直接填数字保存。 */
@Composable
private fun SolutionCountDialog(
    color: PlantColor,
    current: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var text by remember(color) { mutableStateOf(current.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${color.displayName}色培养液") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() } },
                label = { Text("已有数量") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.toIntOrNull() ?: current) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
