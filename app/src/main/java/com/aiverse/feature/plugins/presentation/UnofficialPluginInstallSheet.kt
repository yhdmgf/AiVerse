package com.aiverse.feature.plugins.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import compose.icons.FeatherIcons
import compose.icons.feathericons.AlertCircle
import kotlin.math.ceil

/** 非官方插件安装前必须阅读的时长：读完才允许继续。 */
private const val READ_SECONDS = 2

private const val STEP_INFO = 0
private const val STEP_RISK = 1
private const val STEP_COUNT = 2

/**
 * 非官方插件安装确认：压成两步（插件信息 → 风险说明）。
 *
 * 风险说明这一步必须停留阅读 [READ_SECONDS] 秒才能继续：按钮下方用灰色小字倒数
 * 「请阅读 2 秒」→ 2 → 1，读完后按钮才从「我已阅读并理解」变为可点。
 * 这样用户读的就是真正的风险正文，而不是在一个只有倒计时的页面上干等。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UnofficialPluginInstallSheet(
    item: PluginStoreItem,
    languageTag: String,
    installing: Boolean,
    trailingLabel: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    var step by rememberSaveable(item.source.id, item.plugin.id) { mutableIntStateOf(STEP_INFO) }
    // 阅读进度只在本次弹层里累计；关掉重开会重新计时，避免「划走再回来」直接绕过提示。
    val readProgress = remember(item.source.id, item.plugin.id) { Animatable(0f) }
    val readDone = readProgress.value >= 1f
    val wholeSecondsLeft = ceil((1f - readProgress.value) * READ_SECONDS).toInt().coerceAtLeast(0)

    // 进入风险说明就开始计时；离开这一步就停住，不会被后台推进。
    LaunchedEffect(step) {
        if (step == STEP_RISK && readProgress.value < 1f) {
            readProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = READ_SECONDS * 1000, easing = LinearEasing)
            )
        }
    }

    AdaptiveModalBottomSheet(
        onDismissRequest = { if (!installing) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.semanticColors.cardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.82f).dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Text(
                    text = stringResource(
                        R.string.plugins_unofficial_install_title,
                        item.plugin.name.resolve(languageTag)
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(
                        R.string.plugins_unofficial_install_step,
                        step + 1,
                        STEP_COUNT
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally { width -> width / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally { width -> -width / 4 } + fadeOut())
                    },
                    label = "unofficial-install-step"
                ) { current ->
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        when (current) {
                            STEP_INFO -> UnofficialInstallInfoStep(item, languageTag, t.scale(64))
                            else -> UnofficialInstallRiskStep(item)
                        }
                    }
                }
            }

            HorizontalDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    TextButton(onClick = onDismiss, enabled = !installing) {
                        Text(stringResource(R.string.plugins_unofficial_cancel))
                    }
                    Button(
                    onClick = {
                        if (step == STEP_INFO) step = STEP_RISK else onConfirm()
                    },
                    enabled = !installing && (step != STEP_RISK || readDone),
                    modifier = Modifier.weight(1f)
                ) {
                        Text(
                            when {
                                step == STEP_INFO -> stringResource(R.string.plugins_unofficial_continue)
                                installing -> stringResource(R.string.plugins_installing)
                                else -> trailingLabel ?: stringResource(R.string.plugins_install)
                            }
                        )
                    }
                }

                // 风险说明这步的阅读门：灰色小字倒数，读完后消失；按钮同步解锁。
                if (step == STEP_RISK && !installing) {
                    Text(
                        text = if (readDone) {
                            stringResource(R.string.plugins_unofficial_read_done)
                        } else {
                            stringResource(R.string.plugins_unofficial_read_wait, wholeSecondsLeft)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.semanticColors.subtleText,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = Spacing.sm)
                    )
                }
            }
        }
    }
}

@Composable
private fun UnofficialInstallInfoStep(
    item: PluginStoreItem,
    languageTag: String,
    logoBoxSize: Dp
) {
    val versionText = pluginVersionText(item.plugin.version)
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(logoBoxSize)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(Radius.mdLarge)
                ),
            contentAlignment = Alignment.Center
        ) {
            PluginStoreIconContent(
                logo = item.plugin.logo,
                iconName = item.plugin.icon,
                pluginId = item.plugin.id,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                iconSize = logoBoxSize / 2,
                shape = RoundedCornerShape(Radius.mdLarge)
            )
        }
    }
    Text(
        text = item.plugin.name.resolve(languageTag),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = "$versionText · ${item.plugin.author}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        text = item.plugin.description.resolve(languageTag),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    HorizontalDivider()
    Text(
        text = stringResource(R.string.plugins_store_detail_source),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        text = item.plugin.repository,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = stringResource(R.string.plugins_store_detail_index_source) + "  " + item.source.name,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun UnofficialInstallRiskStep(item: PluginStoreItem) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.semanticColors.warningContainer,
        contentColor = MaterialTheme.semanticColors.onWarningContainer,
        shape = RoundedCornerShape(Radius.mdLarge)
    ) {
        Row(
            modifier = Modifier.padding(Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.Top
        ) {
            Icon(FeatherIcons.AlertCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.plugins_unofficial_risk_notice),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    Text(
        text = stringResource(R.string.plugins_unofficial_risk_execution),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        text = stringResource(R.string.plugins_unofficial_risk_source),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        text = stringResource(R.string.plugins_unofficial_risk_files),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(Radius.mdLarge)
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(
                text = stringResource(R.string.plugins_unofficial_risk_footer),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.plugins_store_detail_source) + "  " + item.plugin.repository,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(R.string.plugins_store_detail_index_source) + "  " + item.source.name,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
