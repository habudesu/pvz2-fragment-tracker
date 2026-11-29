package com.pvz2tool.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pvz2tool.domain.DisplaySection
import com.pvz2tool.domain.PlantCardUi
import com.pvz2tool.ui.common.PlantImage
import com.pvz2tool.ui.common.dimOverlay

/** 「可升阶」徽标圆角，提到文件顶层避免每张卡每次重组都 new。 */
private val BadgeShape = RoundedCornerShape(6.dp)

/**
 * 网格中的单张卡片：完整图片 + 标题 + 阶数状态 + 碎片加减。
 * - 点击卡片：编辑进度。
 * - 长按：弹出菜单（编辑进度 / 编辑卡片信息）。不提供删除。
 * 图片用 Fit 完整显示，不再裁掉上下两截。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlantCardTile(
    card: PlantCardUi,
    onAdd: (Int) -> Unit,
    onEdit: () -> Unit,
    onEditInfo: () -> Unit,
    modifier: Modifier = Modifier,
    // 已完成小节整段弱化：用背景色蒙层代替 alpha 图层
    dimmed: Boolean = false,
    // 平板上同时可见的卡片多，关掉数字切换动画可省下每张卡的子组合成
    animateCount: Boolean = true
) {
    val entity = card.entity
    var menuOpen by remember { mutableStateOf(false) }

    // 已满待五阶的卡片不写「待五阶」，直接给出还差多少碎片
    val statusText = when {
        card.section == DisplaySection.PENDING_MAX ->
            "${entity.currentTier}/${entity.maxTier}阶 · 还需${card.remainingFragments}"
        card.isMaxed -> "${entity.currentTier}/${entity.maxTier}阶 · 已到顶"
        else -> "${entity.currentTier}/${entity.maxTier}阶 · 还需${card.remainingFragments}"
    }

    Box(modifier = modifier.dimOverlay(dimmed, MaterialTheme.colorScheme.background)) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.62f)
                .combinedClickable(
                    onClick = onEdit,
                    onLongClick = { menuOpen = true }
                ),
            // 阴影归零：宽屏一屏几十张卡时，阴影纹理缓存容易被挤出后每帧重建
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 图片占满剩余高度并用 Fit，整张图完整可见；可升阶时右上角加小徽标
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    PlantImage(
                        url = entity.imageUrl,
                        title = entity.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    PromoteBadge(
                        visible = card.canPromote,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CounterButton(
                        text = "−",
                        enabled = entity.currentFragments > 0,
                        label = "减一",
                        onClick = { onAdd(-1) }
                    )
                    if (animateCount) {
                        AnimatedContent(
                            targetState = entity.currentFragments,
                            transitionSpec = {
                                // 加时新数字从下方滑入，减时从上方滑入；叠加轻微缩放，数字「跳」一下更醒目
                                val direction = if (targetState > initialState) 1 else -1
                                (slideInVertically(tween(160)) { direction * it } +
                                    scaleIn(animationSpec = tween(140), initialScale = 0.7f) +
                                    fadeIn(tween(160)))
                                    .togetherWith(
                                        slideOutVertically(tween(160)) { -direction * it } +
                                            scaleOut(animationSpec = tween(120), targetScale = 0.7f) +
                                            fadeOut(tween(120))
                                    )
                            },
                            contentAlignment = Alignment.Center,
                            label = "fragmentCount",
                            modifier = Modifier.weight(1f)
                        ) { value ->
                            CountText(value)
                        }
                    } else {
                        CountText(entity.currentFragments, Modifier.weight(1f))
                    }
                    CounterButton(
                        text = "+",
                        enabled = true,
                        label = "加一",
                        onClick = { onAdd(1) }
                    )
                }
            }
        }

        // 菜单关闭时不组合：同屏几十张卡，每张挂一份菜单状态是纯开销
        if (menuOpen) {
            DropdownMenu(
                expanded = true,
                onDismissRequest = { menuOpen = false }
            ) {
                DropdownMenuItem(
                    text = { Text("编辑进度") },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text("编辑卡片信息") },
                    onClick = {
                        menuOpen = false
                        onEditInfo()
                    }
                )
            }
        }
    }
}

/** 碎片数文本，卡片里的数字动画与静态显示共用。 */
@Composable
private fun CountText(value: Int, modifier: Modifier = Modifier) {
    Text(
        text = value.toString(),
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth()
    )
}

/** 「可升阶」小徽标。不做动画：每张卡一份 Transition 在长列表里是纯开销。 */
@Composable
private fun PromoteBadge(visible: Boolean, modifier: Modifier = Modifier) {
    if (!visible) return
    Text(
        text = "可升阶",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .clip(BadgeShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}

/**
 * 紧凑加减按钮，卡片与培养液行共用。
 * 三列布局下放不下 M3 的 48dp 最小触达，这里用 30dp 圆钮换取宽度；
 * 培养液行沿横向排得更满，传 24dp 让按钮不至于抢视觉。
 */
@Composable
internal fun CounterButton(
    text: String,
    enabled: Boolean,
    label: String,
    onClick: () -> Unit,
    size: Dp = 30.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
