package com.aiverse.feature.agent.presentation.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aiverse.R
import compose.icons.FeatherIcons
import compose.icons.feathericons.ChevronDown
import compose.icons.feathericons.ChevronUp
import compose.icons.feathericons.ChevronsDown
import compose.icons.feathericons.ChevronsUp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** 滚动停止后按钮在屏上多停留的时间，之后自动淡出，避免长期遮挡正文。 */
internal const val MESSAGE_JUMPER_HIDE_DELAY_MS = 1500L

/** 动画跳转失败（落点被分页/流式改写）后，最多再补几次瞬时定位把它钉到位。 */
private const val MESSAGE_JUMPER_MAX_ATTEMPTS = 2

/**
 * 消息导航按钮：贴在消息列表一侧的一列圆形按钮，从上到下依次是
 * 跳到最上方、上一条、下一条、滚到最下方。
 *
 * 只在「刚滚过列表」的短窗口内出现（滚动中常亮，停下后停留一会儿再淡出），
 * 不滚动时不占位、不遮挡内容。位置固定在右侧并默认垂直居中，底部悬浮层（输入栏 / 键盘）
 * 会遮住时上移到其上方；[enabled] 为 false（偏好设置里关掉「消息导航按钮」）时整组按钮不再出现。
 *
 * [onJumpStart] 在每次跳转前调用：调用方要借此退出「贴底跟随」，并在这段时间内
 * 挡住 `isAtBottom` 监测把跟随重新打开，否则贴底校准循环会在下一帧把视口拽回底部，
 * 表现为「跳上去又自己回来」。[onJumpEnd] 在跳转结束后调用（被新的跳转打断时不调用，
 * 保护期由新一次跳转接着持有）。[onJumpToBottom] 在跳到底部之后调用，用于恢复跟随。
 *
 * [items] 是列表的全部渲染项，[isAnchor] 判定其中哪一项是「对话正文」。上一条 / 下一条只在正文项
 * 之间移动：整轮折叠头、思考块、工具卡片与分组都不是正文，会被略过，不会成为落脚点。
 */
@Composable
internal fun BoxScope.ChatMessageJumper(
    enabled: Boolean,
    bottomContentPadding: Dp,
    state: LazyListState,
    items: List<ChatRenderItem>,
    isAnchor: (ChatRenderItem) -> Boolean,
    onJumpStart: () -> Unit = {},
    onJumpEnd: () -> Unit = {},
    onJumpToBottom: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    // 协程里要用「最新一版」的 items / isAnchor：跳转可能在列表被分页或流式改写之后才执行。
    val latestItems = rememberUpdatedState(items)
    val latestIsAnchor = rememberUpdatedState(isAnchor)

    // 显示窗口：滚动中常亮，停下后停留 [MESSAGE_JUMPER_HIDE_DELAY_MS] 再淡出。
    // 每次点按钮把 ping 加一，collectLatest 会取消上一次待命的 delay 重新计时，
    // 所以连点时按钮不会沿用到一半的计时突然消失。
    // 组合期不直接读 state.isScrollInProgress（那样每次滚动开始/结束都会重组宿主大函数，
    // 是快速滚动掉帧的主要放大器），改在这里用 snapshotFlow 观察——只重组这个小组件。
    var visible by remember { mutableStateOf(false) }
    var ping by remember { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress to ping }.collectLatest { (scrolling, _) ->
            if (scrolling) {
                visible = true
            } else {
                delay(MESSAGE_JUMPER_HIDE_DELAY_MS)
                visible = false
            }
        }
    }

    // 同一时刻只保留一次跳转：连点时不取消旧动画的话，两次滚动会互相抢占
    // LazyListState 的滚动锁，表现就是「动画停在一半」。
    var jumpJob by remember { mutableStateOf<Job?>(null) }

    // 按 item 的稳定 key 定位，而不是按点击瞬间算出的下标：
    // 滚到接近顶部会触发「加载更多历史」，头部插入 item 后旧下标指向的已经是别的项，
    // 动画继续朝那个错位的下标滚，落点就停在半路。key 不会漂。
    // 动画结束再校验一次落点，对不上就用 scrollToItem 瞬时钉到位（用户中途打断时
    // animateScrollToItem 会抛取消异常，不会走到这里，不会和用户手势抢）。
    //
    // 只有目标当前就在视口里才做动画：animateScrollToItem 要滚过中间的内容，
    // 目标在一条超长回复（拆块后单块可能几屏高）另一侧时要一段段挪过去，
    // 表现为「先在这条长消息里慢慢挪一两秒才落到目标」。导航按钮要的是“一步到位”，
    // 所以目标不在屏上时直接用 scrollToItem 瞬时定位，和「跳到最上方/最下方」一致。
    suspend fun scrollToKey(key: String) {
        repeat(MESSAGE_JUMPER_MAX_ATTEMPTS) { attempt ->
            val list = latestItems.value
            val index = list.indexOfFirst { it.key == key }
            if (index < 0) return
            val visible = state.layoutInfo.visibleItemsInfo
            val onScreen = visible.isNotEmpty() &&
                index >= visible.first().index && index <= visible.last().index
            if (attempt == 0 && onScreen) {
                state.animateScrollToItem(index)
            } else {
                state.scrollToItem(index)
            }
            val landed = list.getOrNull(state.firstVisibleItemIndex)?.key
            if (landed == key) return
        }
    }

    suspend fun scrollToBottom() {
        val lastIndex = state.layoutInfo.totalItemsCount - 1
        if (lastIndex >= 0) {
            state.scrollToItem(lastIndex, Int.MAX_VALUE)
            onJumpToBottom()
        }
    }

    fun startJump(block: suspend (List<ChatRenderItem>) -> Unit) {
        onJumpStart()
        visible = true
        ping++
        jumpJob?.cancel()
        jumpJob = scope.launch {
            block(latestItems.value)
            onJumpEnd()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        var jumperHeightPx by remember { mutableIntStateOf(0) }
        AnimatedVisibility(
            visible = enabled && visible,
            modifier = Modifier
                .onSizeChanged { jumperHeightPx = it.height }
                .align(Alignment.CenterEnd)
                .offset {
                    // 默认屏幕垂直居中；底部悬浮层（输入栏 / 键盘）会盖住时上移最少必要量（issue #728）。
                    // 不能直接按 bottomContentPadding 的一半上移：它常驻含输入栏高度，键盘没弹起时也会偏上。
                    val halfSpare = ((constraints.maxHeight - jumperHeightPx) / 2).coerceAtLeast(0)
                    val overlap = bottomContentPadding.roundToPx() - halfSpare
                    IntOffset(0, -overlap.coerceIn(0, halfSpare))
                },
            enter = slideInHorizontally(initialOffsetX = { it * 2 }),
            exit = slideOutHorizontally(targetOffsetX = { it * 2 })
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 跳到最上方：首条消息。下标 0 不会被插入的项挪走，直接用。
                JumperButton(
                    description = stringResource(R.string.chat_message_jumper_top),
                    onClick = { startJump { state.scrollToItem(0) } }
                ) {
                    Icon(
                        imageVector = FeatherIcons.ChevronsUp,
                        contentDescription = null,
                        modifier = Modifier.padding(4.dp)
                    )
                }
                // 上一条：先退回「当前视口顶部所属的那条消息」的开头，再往前找上一条正文。
                // 必须先归位到所属消息再往前一步，才能和「下一条」对称：否则超长回复被拆成
                // 多个 chunk 时，上一条只是在同一段回复的 chunk 之间来回（视口几乎不动，
                // 看起来像「已经是这条了，再点没反应」）。
                JumperButton(
                    description = stringResource(R.string.chat_message_jumper_previous),
                    onClick = {
                        startJump { list ->
                            if (list.isEmpty()) return@startJump
                            val anchorOf = latestIsAnchor.value
                            val top = state.firstVisibleItemIndex.coerceIn(0, list.lastIndex)
                            var index = ownerAnchorIndex(list, top, anchorOf) - 1
                            while (index >= 0 && !anchorOf(list[index])) index--
                            if (index >= 0) scrollToKey(list[index].key) else state.scrollToItem(0)
                        }
                    }
                ) {
                    Icon(
                        imageVector = FeatherIcons.ChevronUp,
                        contentDescription = null,
                        modifier = Modifier.padding(4.dp)
                    )
                }
                // 下一条：视口顶部之后最近的一条正文；后面没有正文时停到列表最下方。
                JumperButton(
                    description = stringResource(R.string.chat_message_jumper_next),
                    onClick = {
                        startJump { list ->
                            val anchorOf = latestIsAnchor.value
                            var index = state.firstVisibleItemIndex + 1
                            while (index < list.size && !anchorOf(list[index])) index++
                            if (index < list.size) scrollToKey(list[index].key) else scrollToBottom()
                        }
                    }
                ) {
                    Icon(
                        imageVector = FeatherIcons.ChevronDown,
                        contentDescription = null,
                        modifier = Modifier.padding(4.dp)
                    )
                }
                // 滚到最下方：最后一项贴底（Int.MAX_VALUE 让 LazyColumn 自己刹到底部）。
                JumperButton(
                    description = stringResource(R.string.chat_message_jumper_bottom),
                    onClick = { startJump { scrollToBottom() } }
                ) {
                    Icon(
                        imageVector = FeatherIcons.ChevronsDown,
                        contentDescription = null,
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }
        }
    }
}

/**
 * 返回「包含下标 [from] 这条内容的正文项」的下标：从 [from] 往前找最近的 anchor。
 * 超长回复拆成多个 chunk 时，chunk 只有首块是 anchor，靠它把整段回复归到一条消息上。
 * 前面没有任何正文时返回 -1。
 */
private fun ownerAnchorIndex(
    items: List<ChatRenderItem>,
    from: Int,
    isAnchor: (ChatRenderItem) -> Boolean
): Int {
    if (items.isEmpty()) return -1
    var index = from.coerceIn(0, items.lastIndex)
    while (index >= 0 && !isAnchor(items[index])) index--
    return index
}

/** 单个跳转按钮：圆形、半透明表面色，与消息卡片同一层次。 */
@Composable
private fun JumperButton(
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        // 用无点击重载的 Surface + clickable：形状裁剪先于点击，水波纹不会溢出圆角。
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        shape = CircleShape,
        tonalElevation = 4.dp,
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp).copy(alpha = 0.65f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        // contentDescription 挂在按钮语义上，四个方向在无障碍读屏里能区分开。
        content()
    }
}
