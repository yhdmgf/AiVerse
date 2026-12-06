package com.aiverse.feature.agent.presentation.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.chatPanelSurface
import com.aiverse.feature.agent.domain.tool.picker.PendingPicker

/**
 * 宿主单选选择器面板（`askUser.pick`，issue #483）。
 * 内联 Surface 形态对齐 [AskUserQuestionPanel]：点选项行即选中并确认；也可取消。
 *
 * @param request 待选择的请求（标题、选项、来源插件）。
 * @param onConfirm 用户选定某项，回传选项 id。
 * @param onCancel 用户关闭 / 取消选择。
 * @param forceCollapse true 时同帧收起面板（余额面板展开时避免叠加顶开输入框）。
 */
@Composable
fun AskPickerPanel(
    request: PendingPicker,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
    forceCollapse: Boolean = false
) {
    var selectedId by remember(request.id) { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        color = chatPanelSurface(),
        shape = RoundedCornerShape(LocalUIDensityTokens.current.cardCorner),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Text(
                text = request.title.ifBlank { stringResource(R.string.picker_default_title) },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            if (request.pluginId.isNotBlank()) {
                Text(
                    text = request.pluginId,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(Modifier.height(Spacing.md))
                request.options.forEach { option ->
                    val isSelected = option.id == selectedId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LocalUIDensityTokens.current.buttonCorner))
                            .clickable {
                                selectedId = option.id
                                onConfirm(option.id)
                            }
                            .padding(vertical = Spacing.xs, horizontal = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onConfirm(option.id) },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(Spacing.sm))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            if (option.description.isNotBlank()) {
                                Text(
                                    text = option.description,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.Start)) {
                    AgentActionButton(
                        text = stringResource(R.string.picker_cancel),
                        onClick = onCancel,
                        tone = AgentActionTone.Neutral,
                        pill = true
                    )
                }
            }
        }
    }
}
