package com.pvz2tool.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pvz2tool.data.entity.FifthTierStatus
import com.pvz2tool.data.entity.PlantCardEntity
import com.pvz2tool.data.entity.orderRank

/**
 * 编辑已有卡片的基础信息（新增植物随版本更新，不再手动创建）。
 *
 * 状态只允许单向提升：NEVER → PENDING → HAS，因此下拉项按当前状态过滤；
 * NEVER 的封顶阶数同样不允许从 3 调到 1。
 */
@Composable
fun CardEditorDialog(
    initial: PlantCardEntity,
    onDismiss: () -> Unit,
    onSave: (String, String?, FifthTierStatus, Int) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial.title) }
    var url by remember(initial) { mutableStateOf(initial.imageUrl ?: "") }
    var status by remember(initial) { mutableStateOf(initial.fifthTierStatus) }
    var neverMax by remember(initial) {
        mutableStateOf(
            if (initial.fifthTierStatus == FifthTierStatus.NEVER_FIFTH &&
                initial.maxTier <= 1
            ) 1 else 3
        )
    }

    // 只能选「当前及更高」的状态
    val minRank = initial.fifthTierStatus.orderRank
    val statusOptions = FifthTierStatus.entries
        .filter { it.orderRank >= minRank }
        .sortedBy { it.orderRank }

    // NEVER 封顶 3 的卡不允许调回 1
    val neverOptions = if (initial.fifthTierStatus == FifthTierStatus.NEVER_FIFTH &&
        initial.maxTier >= 3
    ) listOf(3) else listOf(1, 3)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑卡片") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("植物名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("图片 URL（可留空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                EditorLabel("五阶状态")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    statusOptions.forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(statusLabel(s)) }
                        )
                    }
                }

                if (status == FifthTierStatus.NEVER_FIFTH) {
                    EditorLabel("封顶阶数")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        neverOptions.forEach { n ->
                            FilterChip(
                                selected = neverMax == n,
                                onClick = { neverMax = n },
                                label = { Text("$n 阶") }
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "封顶：${if (status == FifthTierStatus.HAS_FIFTH) 5 else 4} 阶",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val requestedMax = when (status) {
                        FifthTierStatus.HAS_FIFTH -> 5
                        FifthTierStatus.PENDING_FIFTH -> 4
                        FifthTierStatus.NEVER_FIFTH -> neverMax
                    }
                    onSave(
                        title.trim(),
                        url.trim().ifBlank { null },
                        status,
                        requestedMax
                    )
                },
                enabled = title.isNotBlank()
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun EditorLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

/** 状态的界面文案，设置页与编辑弹窗共用。 */
fun statusLabel(status: FifthTierStatus): String = when (status) {
    FifthTierStatus.HAS_FIFTH -> "已开放五阶"
    FifthTierStatus.PENDING_FIFTH -> "待五阶"
    FifthTierStatus.NEVER_FIFTH -> "无五阶"
}
