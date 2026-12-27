package com.aiverse.core.util

import java.util.Locale

/** 费用展示：小额保留 4 位小数，极小值折叠为 <$0.0001。 */
// CI 单测分片烟测：验证 3 路分片并行后的 PR 检查，可随时删除本行。
fun formatCostUsd(cost: Double): String = when {
    cost <= 0.0 -> "$0.00"
    cost < 0.0001 -> "<$0.0001"
    cost < 0.01 -> String.format(Locale.getDefault(), "$%.4f", cost)
    else -> String.format(Locale.getDefault(), "$%.2f", cost)
}
