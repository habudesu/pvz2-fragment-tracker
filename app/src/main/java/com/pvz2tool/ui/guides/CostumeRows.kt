package com.pvz2tool.ui.guides

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pvz2tool.data.entity.PlantColor
import com.pvz2tool.domain.CostumePlant
import com.pvz2tool.domain.costumeId
import com.pvz2tool.ui.common.PlantImage
import com.pvz2tool.ui.common.dimOverlay
import com.pvz2tool.ui.home.CollapseArrow
import com.pvz2tool.ui.home.indicatorColor

/** 勾选框圆角，提到文件顶层避免每个勾选框每次重组都 new。 */
private val CheckboxShape = RoundedCornerShape(4.dp)

/** 装扮小节的一级表头：未完成 / 已完成 + 株数与件数。 */
@Composable
internal fun CostumeGroupHeader(
    completed: Boolean,
    plantCount: Int,
    costumeCount: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    startPadding: Dp = 10.dp
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = startPadding, end = 14.dp, top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CollapseArrow(collapsed = collapsed, tint = MaterialTheme.colorScheme.primary)
        Text(
            text = if (completed) "已完成" else "未完成",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 2.dp)
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "$plantCount 株 · $costumeCount 件",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 装扮小节的二级颜色表头：色点 + 白卡/绿卡… + 已拥有装扮数。 */
@Composable
internal fun CostumeColorHeader(
    color: PlantColor,
    owned: Int,
    total: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    startPadding: Dp = 34.dp
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = startPadding, end = 14.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CollapseArrow(collapsed = collapsed, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier
                .padding(start = 2.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(color.indicatorColor())
        )
        Text(
            text = "${color.displayName}卡",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp)
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "已拥有 $owned/$total",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 单个植物一行：左侧植物图片（约主页卡片图片高度的一半），
 * 右侧每件装扮一个「复选框 + 名称」，点整行即可切换是否拥有。
 * 已完成分组整行降透明度。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlantCostumeRow(
    entry: CostumePlant,
    imageUrl: String?,
    ownedIds: Set<String>,
    dimmed: Boolean,
    onToggleOwned: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .dimOverlay(dimmed, MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlantImage(
            url = imageUrl,
            title = entry.plant,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(52.dp)
        )
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            entry.costumes.forEach { costume ->
                val id = costumeId(entry.plant, costume)
                Row(
                    modifier = Modifier
                        .clickable { onToggleOwned(id) }
                        .padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CostumeCheckbox(checked = id in ownedIds)
                    Text(
                        text = costume,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * 轻量勾选框：M3 Checkbox 自带 48dp 最小触达与状态动画，
 * 装扮行同屏几十个时这些开销比勾选本身还大；整行已经是可点区域。
 */
@Composable
private fun CostumeCheckbox(checked: Boolean, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CheckboxShape)
            .background(if (checked) accent else Color.Transparent)
            .border(
                width = 1.5.dp,
                color = if (checked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = CheckboxShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
