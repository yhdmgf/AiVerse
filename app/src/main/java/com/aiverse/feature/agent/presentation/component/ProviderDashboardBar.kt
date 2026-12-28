package com.aiverse.feature.agent.presentation.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aiverse.core.ui.Motion
import com.aiverse.core.ui.motionTween
import com.aiverse.core.ui.expandEnter
import com.aiverse.core.ui.expandExit
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.chatPanelGlassOr
import com.aiverse.core.theme.semanticColors
import com.aiverse.R
import com.aiverse.feature.settings.domain.model.AdaptiveCardAction
import com.aiverse.feature.settings.domain.model.AdaptiveCardRoot
import com.aiverse.feature.settings.domain.model.ProviderDashboardState
import com.aiverse.core.ui.ExpandableChevronIcon
import compose.icons.FeatherIcons
import compose.icons.feathericons.AlertCircle
import compose.icons.feathericons.ChevronDown
import compose.icons.feathericons.ChevronUp

/**
 * 位于聊天输入框上方的自定义面板栏。
 * 基于 Adaptive Cards 声明式规范，支持任意自定义排版与交互。
 */
@Composable
fun ProviderDashboardBar(
    state: ProviderDashboardState,
    onRefresh: () -> Unit,
    maxExpandedBodyHeight: Dp,
    modifier: Modifier = Modifier,
    forceCollapse: Boolean = false,
    imeVisible: Boolean = false,
    onRefreshByButton: () -> Unit = {},
    onExpandedChange: (Boolean) -> Unit = {},
    busy: Boolean = false,
    onSubmit: ((actionId: String, formValues: Map<String, Any>) -> Unit)? = null
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    var hasBodyFocus by remember { mutableStateOf(false) }
    val formState = remember { mutableStateMapOf<String, Any>() }

    // 弹窗叠加时同帧收起；键盘弹出时仅在焦点不在面板输入框内才收起。
    // 面板输入框自身获得焦点后进入键盘输入，不应因 imeVisible 把正在编辑的卡片折叠掉。
    val collapseForIme = imeVisible && !hasBodyFocus
    val effectiveExpanded = isExpanded && !forceCollapse && !collapseForIme
    // 上报展开状态给外层，供叠加面板联动折叠
    LaunchedEffect(effectiveExpanded) { onExpandedChange(effectiveExpanded) }

    val cardBgColor = chatPanelGlassOr(MaterialTheme.semanticColors.surfaceGlass)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)

    // 刷新期间沿用上一张卡片、只亮起转角；否则展开内容会先被「获取中」行顶掉，完成后再重新展开一次。
    var lastCard by remember { mutableStateOf<AdaptiveCardRoot?>(null) }
    val cardContent: @Composable (card: AdaptiveCardRoot, showBusy: Boolean) -> Unit = { card, showBusy ->
        val sideEffects = rememberCardSideEffectHandler()
        val onCardAction: (AdaptiveCardAction) -> Unit = { action ->
            if (action is AdaptiveCardAction.Submit) {
                if (!showBusy) onSubmit?.invoke(action.actionId, formState.toMap())
            } else {
                sideEffects(action)
            }
        }

        // ── 顶部单行常驻栏（点击展开/折叠） ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isExpanded = !effectiveExpanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 顶行始终是收起态内容：展开时它充当标题行，正文在其下方展开。
            Box(modifier = Modifier.weight(1f)) {
                AdaptiveCardView(
                    card = card,
                    isExpanded = false,
                    onAction = onCardAction,
                    onRefresh = onRefreshByButton,
                    formState = formState,
                    onSubmit = { actionId, _, values -> if (!showBusy) onSubmit?.invoke(actionId, values) }
                )
            }

            if (showBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(Spacing.xs))
            }

            Spacer(Modifier.width(Spacing.sm))

            ExpandableChevronIcon(
                expanded = effectiveExpanded,
                contentDescription = if (effectiveExpanded) {
                    stringResource(R.string.common_collapse)
                } else {
                    stringResource(R.string.common_expand)
                },
                size = 18.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // ── 展开状态内容（平滑自上而下展开、自下而上收起） ──
        AnimatedVisibility(
            visible = effectiveExpanded,
            enter = expandEnter(),
            exit = expandExit()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxExpandedBodyHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                // 卡片 Body 展开渲染
                AdaptiveCardView(
                    card = card,
                    isExpanded = true,
                    onAction = onCardAction,
                    onRefresh = onRefreshByButton,
                    formState = formState,
                    onSubmit = { actionId, _, values -> if (!showBusy) onSubmit?.invoke(actionId, values) }
                )
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .focusGroup()
            .onFocusChanged { hasBodyFocus = it.hasFocus }
            .padding(bottom = Spacing.xs)
            .clip(RoundedCornerShape(Radius.lg))
            .border(1.dp, borderColor, RoundedCornerShape(Radius.lg)),
        shape = RoundedCornerShape(Radius.lg),
        color = cardBgColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = 10.dp)
        ) {
            when (state) {
                is ProviderDashboardState.Loading -> {
                    val previous = lastCard
                    if (previous != null) {
                        cardContent(previous, true)
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(
                                text = stringResource(R.string.dashboard_fetching),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is ProviderDashboardState.Error -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.xs))
                            .clickable { onRefresh() }
                            .padding(vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = FeatherIcons.AlertCircle,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.dashboard_fetch_failed_retry),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is ProviderDashboardState.Success -> {
                    SideEffect { lastCard = state.result.card }
                    cardContent(state.result.card, busy)
                }
                ProviderDashboardState.Hidden -> Unit
                ProviderDashboardState.Idle -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRefresh() }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.dashboard_tap_to_query),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
