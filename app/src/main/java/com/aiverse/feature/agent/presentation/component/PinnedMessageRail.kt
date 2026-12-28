package com.aiverse.feature.agent.presentation.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiverse.R
import com.aiverse.feature.agent.presentation.AgentUIMessage
import com.aiverse.feature.agent.presentation.pinnedTagLabel
import kotlin.math.roundToInt

/** 左缘粘住标签的 8 色索引色板（每会话上限 8 条，颜色互不重复）。 */
internal val PINNED_TAG_COLORS: List<Color> = listOf(
    Color(0xFFFFB4AB),
    Color(0xFFFFD8A8),
    Color(0xFFF6E27F),
    Color(0xFFA8DDB5),
    Color(0xFF9ADBE8),
    Color(0xFFB8C4FF),
    Color(0xFFD9B8FF),
    Color(0xFFFFB8D9)
)

internal fun pinnedTagColor(index: Int): Color =
    PINNED_TAG_COLORS[((index % PINNED_TAG_COLORS.size) + PINNED_TAG_COLORS.size) % PINNED_TAG_COLORS.size]

private val PinnedTagShape = RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)

/**
 * 消息区左缘的粘住标签列（#807）：脱离文档流、悬浮在列表之上，不挤占正文宽度。
 * 标签按消息在会话内的时间顺序排列；点击跳到对应消息，长按取消粘住；
 * 视口内可见的粘住消息对应标签放大并加描边高亮。
 */
@Composable
internal fun PinnedMessageRail(
    pins: List<AgentUIMessage>,
    visibleMessageIds: Set<String>,
    onPinClick: (AgentUIMessage) -> Unit,
    onPinLongPress: (AgentUIMessage) -> Unit,
    bottomContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    if (pins.isEmpty()) return
    val imageLabel = stringResource(R.string.chat_pinned_image_label)
    val attachmentLabel = stringResource(R.string.chat_pinned_attachment_label)
    val fallbackLabel = stringResource(R.string.chat_pinned_fallback_label)
    val unpinHint = stringResource(R.string.chat_pinned_long_press_hint)
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        var railHeightPx by remember { mutableIntStateOf(0) }
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset {
                    // 与消息导航同一套底部避让（issue #831）：默认垂直居中，被输入栏/键盘盖住时
                    // 上移最少必要量，避免靠下的标签被底部悬浮层挡住。
                    val halfSpare = ((constraints.maxHeight - railHeightPx) / 2).coerceAtLeast(0)
                    val overlap = bottomContentPadding.roundToPx() - halfSpare
                    IntOffset(0, -overlap.coerceIn(0, halfSpare))
                }
                .onSizeChanged { railHeightPx = it.height }
                .padding(start = 2.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            pins.forEachIndexed { index, message ->
                val label = remember(message.content, message.attachments, imageLabel, attachmentLabel) {
                    pinnedTagLabel(
                        content = message.content,
                        attachments = message.attachments,
                        imageLabel = imageLabel,
                        attachmentLabel = attachmentLabel,
                        fallbackLabel = fallbackLabel
                    )
                }
                PinnedTag(
                    label = label,
                    backgroundColor = pinnedTagColor(index),
                    highlighted = message.id in visibleMessageIds,
                    onClick = { onPinClick(message) },
                    onLongClick = { onPinLongPress(message) },
                    tagDescription = stringResource(R.string.chat_pinned_tag_description, label, unpinHint)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedTag(
    label: String,
    backgroundColor: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    tagDescription: String
) {
    val scale by animateFloatAsState(
        targetValue = if (highlighted) 1.10f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "pinned-tag-scale"
    )
    val shape = PinnedTagShape
    Surface(
        modifier = Modifier
            .size(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics { this.contentDescription = tagDescription },
        shape = shape,
        color = backgroundColor,
        border = if (highlighted) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        shadowElevation = if (highlighted) 6.dp else 3.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = Color(0xFF2B1B1B),
                fontSize = 11.sp,
                lineHeight = 12.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/** 粘住瞬间的飞行动效状态：小标签从气泡操作行（[from]）飞到左缘标签位（[to]），坐标相对内容层左上角。 */
internal data class PinnedFlyState(
    val key: Long,
    val label: String,
    val color: Color,
    val from: Offset,
    val to: Offset
)

/** 约 200ms 的小标签飞行动效（#807），配合 Rail 新标签出现。 */
@Composable
internal fun PinnedFlyOverlay(
    state: PinnedFlyState?,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state == null) return
    val progress = remember(state.key) { Animatable(0f) }
    val currentOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(state.key) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
        )
        currentOnFinished()
    }
    val fraction = progress.value
    val x = state.from.x + (state.to.x - state.from.x) * fraction
    val y = state.from.y + (state.to.y - state.from.y) * fraction
    val alpha = 1f - (fraction * fraction * fraction)
    val scale = 1f - fraction * 0.25f
    Box(
        modifier = modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(32.dp)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
            .clip(PinnedTagShape)
            .background(state.color, PinnedTagShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = state.label,
            color = Color(0xFF2B1B1B),
            fontSize = 11.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}
