package com.pvz2tool.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pvz2tool.PvzApplication
import com.pvz2tool.data.repo.AppSettings
import com.pvz2tool.ui.common.LocalWideLayout
import com.pvz2tool.ui.guides.GuidesRoute
import com.pvz2tool.ui.home.HomeRoute
import com.pvz2tool.ui.settings.SettingsRoute
import com.pvz2tool.ui.theme.AppTheme

/** 底部导航的三个页面；用枚举名保存，旋转屏幕后不丢。 */
private enum class Tab(val label: String, val icon: ImageVector) {
    STATS("统计", Icons.Default.Home),
    GUIDES("攻略", Icons.AutoMirrored.Filled.List),
    SETTINGS("设置", Icons.Default.Settings)
}

/**
 * 应用根：单 Activity + 导航（统计 / 攻略 / 设置）。
 * 手机用底部导航，平板/横屏（宽 ≥ 600dp）改用左侧 NavigationRail。
 * 系统返回键在非统计页时先回到统计页。
 */
@Composable
fun AppRoot() {
    val context = LocalContext.current
    // remember 避免每次重组都去拿依赖容器
    val settingsRepository = remember(context) {
        (context.applicationContext as PvzApplication).container.settingsRepository
    }
    // 主题设置从 DataStore 读取；初始给默认值，读到后自动刷新
    val settings by settingsRepository.settings.collectAsState(initial = AppSettings())
    var tabName by rememberSaveable { mutableStateOf(Tab.STATS.name) }
    val tab = Tab.valueOf(tabName)

    BackHandler(enabled = tab != Tab.STATS) { tabName = Tab.STATS.name }

    AppTheme(
        themeMode = settings.themeMode,
        colorScheme = settings.colorScheme,
        pureBlack = settings.pureBlack
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 600.dp
            // 各 tab 的滚动位置、展开状态等随页面保活，切走再切回来不回到顶部
            val tabStates = rememberSaveableStateHolder()
            CompositionLocalProvider(LocalWideLayout provides isWide) {
                if (isWide) {
                    // 平板/横屏：左侧竖排导航，内容区占满剩余宽度
                    Row(Modifier.fillMaxSize()) {
                        NavigationRail {
                            Tab.entries.forEach { entry ->
                                NavigationRailItem(
                                    selected = tab == entry,
                                    onClick = { tabName = entry.name },
                                    icon = { Icon(entry.icon, contentDescription = entry.label) },
                                    label = { Text(entry.label) }
                                )
                            }
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .navigationBarsPadding()
                        ) {
                            // 平板上的页面内容宽、节点多，整页平移动画开销高且拖慢换页，直接切换
                            TabContent(tab, tabStates)
                        }
                    }
                } else {
                    Scaffold(
                        bottomBar = {
                            NavigationBar {
                                Tab.entries.forEach { entry ->
                                    NavigationBarItem(
                                        selected = tab == entry,
                                        onClick = { tabName = entry.name },
                                        icon = { Icon(entry.icon, contentDescription = entry.label) },
                                        label = { Text(entry.label) }
                                    )
                                }
                            }
                        }
                    ) { padding ->
                        // 各页面自带 Scaffold 顶栏，状态栏内边距由页面的 TopAppBar 处理；
                        // 这里只给底部导航让位，避免顶部被重复垫高一截
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(bottom = padding.calculateBottomPadding())
                        ) {
                            AnimatedTabContent(tab, tabStates)
                        }
                    }
                }
            }
        }
    }
}

/** tab 对应的页面内容；用 SaveableStateProvider 按 tab 保活各自的可保存状态。 */
@Composable
private fun TabContent(tab: Tab, tabStates: SaveableStateHolder) {
    tabStates.SaveableStateProvider(tab.name) {
        when (tab) {
            Tab.STATS -> HomeRoute()
            Tab.GUIDES -> GuidesRoute()
            Tab.SETTINGS -> SettingsRoute()
        }
    }
}

/** 手机端的 tab 整页平移切换。 */
@Composable
private fun AnimatedTabContent(tab: Tab, tabStates: SaveableStateHolder) {
    AnimatedContent(
        targetState = tab,
        // 经典平移：按 tab 顺序判断方向，新页整屏滑入、旧页整屏滑出
        transitionSpec = {
            val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
            slideInHorizontally(
                animationSpec = tween(300, easing = FastOutSlowInEasing),
                initialOffsetX = { width -> direction * width }
            ) togetherWith slideOutHorizontally(
                animationSpec = tween(300, easing = FastOutSlowInEasing),
                targetOffsetX = { width -> -direction * width }
            )
        },
        label = "tab"
    ) { shown ->
        TabContent(shown, tabStates)
    }
}
