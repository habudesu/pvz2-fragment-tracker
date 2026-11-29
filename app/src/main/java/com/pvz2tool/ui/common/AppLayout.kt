package com.pvz2tool.ui.common

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 是否使用宽屏外壳（平板/横屏，左侧 NavigationRail）。
 * 由 AppRoot 按实际窗口宽度提供，页面统一读取：
 * 页面自己读 LocalConfiguration 会和外壳的断点不一致，出现「外层侧栏、内层手机布局」。
 */
val LocalWideLayout = staticCompositionLocalOf { false }
