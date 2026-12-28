package com.aiverse.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing

/** 骨架屏流光一个周期的时长：比微交互慢，加载态本身不该成为视觉焦点。 */
private const val SHIMMER_PERIOD_MS = 1400

/** 单行骨架的高度：44dp 图标加上下各 12dp 内边距。 */
private val PLUGIN_STORE_SKELETON_ROW_HEIGHT = 68.dp

@Composable
private fun pluginMotionEnabled(): Boolean {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
}

@Composable
private fun rememberPluginShimmerProgress(): State<Float> {
    val transition = rememberInfiniteTransition(label = "skeleton-shimmer")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(SHIMMER_PERIOD_MS, easing = LinearEasing)
        ),
        label = "skeleton-shimmer-progress"
    )
}

@Composable
private fun PluginSkeletonBox(
    width: Dp?,
    fraction: Float?,
    height: Dp,
    shape: Shape,
    animate: Boolean
) {
    val progress = if (animate) rememberPluginShimmerProgress() else rememberUpdatedState(-1f)
    val base = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.10f)
    val highlight = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    val modifier = when {
        width != null -> Modifier.width(width).height(height)
        fraction != null -> Modifier.fillMaxWidth(fraction).height(height)
        else -> Modifier.fillMaxWidth().height(height)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val band = size.width * 0.6f
                val travel = size.width + band
                onDrawWithContent {
                    drawRect(base)
                    val x = progress.value * travel - band
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, highlight, Color.Transparent),
                            start = Offset(x, 0f),
                            end = Offset(x + band, size.height)
                        )
                    )
                }
            }
    )
}

/**
 * 与插件商店行同构的骨架：圆角图标位 + 名称、作者与版本、描述三行 + 行尾箭头位。
 *
 * [fillHeight] 为 true 时按调用方给的最大高度自动算行数，把整屏铺满；否则固定画 [rows] 行。
 */
@Composable
fun PluginStoreSkeleton(
    rows: Int,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false
) {
    val animate = pluginMotionEnabled()
    val rounded = RoundedCornerShape(Radius.sm)
    val iconShape = RoundedCornerShape(Radius.mdLarge)
    if (fillHeight) {
        BoxWithConstraints(modifier = modifier) {
            val rowHeightPx = with(LocalDensity.current) { PLUGIN_STORE_SKELETON_ROW_HEIGHT.toPx() }
            val count = (constraints.maxHeight / rowHeightPx).toInt().coerceIn(3, 14)
            PluginStoreSkeletonRows(count, animate, rounded, iconShape)
        }
    } else {
        Column(modifier = modifier.fillMaxWidth()) {
            PluginStoreSkeletonRows(rows, animate, rounded, iconShape)
        }
    }
}

@Composable
private fun PluginStoreSkeletonRows(
    rows: Int,
    animate: Boolean,
    rounded: Shape,
    iconShape: Shape
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(rows) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PluginSkeletonBox(width = 44.dp, fraction = null, height = 44.dp, shape = iconShape, animate = animate)
                Spacer(Modifier.width(Spacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    PluginSkeletonBox(
                        width = null,
                        fraction = if (index % 3 == 0) 0.28f else 0.4f,
                        height = 14.dp,
                        shape = rounded,
                        animate = animate
                    )
                    Spacer(Modifier.height(6.dp))
                    PluginSkeletonBox(width = null, fraction = 0.22f, height = 11.dp, shape = rounded, animate = animate)
                    Spacer(Modifier.height(6.dp))
                    PluginSkeletonBox(
                        width = null,
                        fraction = if (index % 2 == 0) 0.82f else 0.64f,
                        height = 11.dp,
                        shape = rounded,
                        animate = animate
                    )
                }
                Spacer(Modifier.width(Spacing.sm))
                PluginSkeletonBox(width = 18.dp, fraction = null, height = 18.dp, shape = rounded, animate = animate)
            }
        }
    }
}
