package com.aiverse.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aiverse.core.theme.LocalLiquidGlassStyle
import com.aiverse.core.theme.LocalUIDensityTokens
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * 全局统一的提示/确认弹窗：
 * - 非液态玻璃档直接委托 Material3 [androidx.compose.material3.AlertDialog]，观感完全不变；
 * - 液态玻璃档换成 Kyant 风格的悬浮玻璃卡片：背景采样层上做高斯模糊 + 色调增强 + 高光描边 + 阴影，
 *   叠半透明玻璃色罩（有背景图/光斑时能透出身后的颜色），没有采样层时回退为半透明 + 白色描边玻璃卡。
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = androidx.compose.material3.AlertDialogDefaults.shape,
    containerColor: Color = androidx.compose.material3.AlertDialogDefaults.containerColor,
    iconContentColor: Color = androidx.compose.material3.AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = androidx.compose.material3.AlertDialogDefaults.titleContentColor,
    textContentColor: Color = androidx.compose.material3.AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = androidx.compose.material3.AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties()
) {
    if (!LocalLiquidGlassStyle.current) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = shape,
            containerColor = containerColor,
            iconContentColor = iconContentColor,
            titleContentColor = titleContentColor,
            textContentColor = textContentColor,
            tonalElevation = tonalElevation,
            properties = properties
        )
        return
    }
    val t = LocalUIDensityTokens.current
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val backdrop = LocalLiquidBackdrop.current
    val liquidShape: Shape = RoundedCornerShape(t.scale(30))
    val surfaceTint = if (light) {
        Color.White.copy(alpha = 0.58f)
    } else {
        Color(0xFF0E1726).copy(alpha = 0.56f)
    }
    val glass = if (backdrop != null && isLiquidBackdropSupported) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { liquidShape },
            effects = {
                vibrancy()
                blur(t.scale(26).toPx())
            },
            highlight = { Highlight.Default },
            shadow = { Shadow.Default },
            onDrawSurface = { drawRect(surfaceTint) }
        )
    } else {
        Modifier
            .background(surfaceTint)
            .border(t.scale(1), Color.White.copy(alpha = 0.45f), liquidShape)
    }
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = t.xs)
                .then(glass)
                .clip(liquidShape)
                .padding(t.xl),
            verticalArrangement = Arrangement.spacedBy(t.xs)
        ) {
            icon?.let { content ->
                CompositionLocalProvider(LocalContentColor provides iconContentColor) {
                    Box(modifier = Modifier.padding(bottom = t.xs)) { content() }
                }
            }
            title?.let { content ->
                CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                    Box(modifier = Modifier.padding(bottom = t.xs)) { content() }
                }
            }
            text?.let { content ->
                CompositionLocalProvider(
                    LocalContentColor provides textContentColor,
                    LocalTextStyle provides MaterialTheme.typography.bodyMedium
                ) {
                    Box { content() }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = t.md),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                dismissButton?.invoke()
                if (dismissButton != null) Spacer(Modifier.width(t.xs))
                confirmButton()
            }
        }
    }
}
