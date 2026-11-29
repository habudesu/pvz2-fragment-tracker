package com.pvz2tool.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pvz2tool.domain.PlantCardUi

/** 编辑进度弹窗：阶数用 Chip 选择（只有几个取值），碎片手动填写；不自动升阶、不扣碎片。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditProgressDialog(
    card: PlantCardUi,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val entity = card.entity
    var tier by remember(card) { mutableStateOf(entity.currentTier) }
    var fragmentText by remember(card) { mutableStateOf(entity.currentFragments.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entity.title) },
        text = {
            Column {
                Text(
                    text = "当前 ${entity.currentTier}/${entity.maxTier} 阶，已有 ${entity.currentFragments} 碎片",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "当前阶数",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (0..entity.maxTier).forEach { option ->
                        FilterChip(
                            selected = tier == option,
                            onClick = { tier = option },
                            label = { Text("$option 阶") }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = fragmentText,
                    onValueChange = { fragmentText = it.filter { c -> c.isDigit() } },
                    label = { Text("当前碎片") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (card.canPromote && tier < entity.maxTier) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "碎片已足够，请手动升阶。",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    tier,
                    fragmentText.toIntOrNull() ?: entity.currentFragments
                )
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
