package com.aiverse.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.LocalHyperOSStyle
import com.aiverse.core.theme.LocalLiquidGlassStyle
import com.aiverse.core.theme.LocalUIDensityTokens

/**
 * 全局统一的精致紧凑型开关组件：
 * - 紧凑尺寸（42.dp × 24.dp），告别 Material 3 默认 Switch 的笨重厚重感；
 * - 纯白微阴影圆形滑块 + 丝滑平移动画；
 * - 浅色模式为品牌蓝 / 柔和浅灰轨道；深色模式为亮蓝 / 暗灰蓝轨道。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val hyperOS = LocalHyperOSStyle.current
    val liquid = LocalLiquidGlassStyle.current
    val t = LocalUIDensityTokens.current

    // 轨道颜色：液态玻璃档用半透明主色 / 玻璃灰，让底下的模糊与折射透出来
    val targetTrackColor = when {
        liquid && checked -> MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
        liquid && isLight -> Color(0xFF6E7B8E).copy(alpha = 0.26f)
        liquid -> Color(0xFFB9C8DE).copy(alpha = 0.30f)
        checked -> MaterialTheme.colorScheme.primary
        isLight -> if (hyperOS) Color(0xFFE6E6E9) else Color(0xFFE2E8F0)
        else -> if (hyperOS) Color(0xFF3A3A3E) else Color(0xFF334155)
    }
    val animatedTrackColor by animateColorAsState(
        targetValue = targetTrackColor,
        animationSpec = tween(durationMillis = 200),
        label = "switchTrackColor"
    )

    // 滑块颜色
    val thumbColor = if (isLight) Color.White else Color(0xFFF8FAFC)

    // 滑块位移：液态玻璃档滑钮做成更宽的胶囊玻璃片，位移按胶囊宽度算
    val trackWidth = if (liquid || hyperOS) t.scale(50) else t.scale(42)
    val trackHeight = if (liquid || hyperOS) t.scale(30) else t.scale(24)
    val thumbWidth = if (liquid) t.scale(30) else trackHeight - t.scale(4)
    val thumbHeight = if (liquid) t.scale(24) else trackHeight - t.scale(4)
    val thumbInset = t.scale(3)
    val liquidShape = RoundedCornerShape(percent = 50)
    val thumbOffset by animateDpAsState(
        targetValue = if (liquid) {
            if (checked) trackWidth - thumbWidth - thumbInset else thumbInset
        } else if (checked) {
            if (hyperOS) t.scale(22) else t.scale(20)
        } else {
            t.scale(2)
        },
        animationSpec = spring(
            dampingRatio = 0.8f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "switchThumbOffset"
    )

    val toggleModifier = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            interactionSource = interactionSource,
            indication = null,
            onValueChange = onCheckedChange
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .then(toggleModifier)
            .size(width = trackWidth, height = trackHeight)
            .clip(if (liquid) liquidShape else RoundedCornerShape(if (hyperOS) t.buttonCorner * 1.5f else t.rMdLarge))
            .background(animatedTrackColor),
        contentAlignment = Alignment.CenterStart
    ) {
        if (liquid) {
            // 液态玻璃开关：玻璃胶囊滑钮（真实模糊 + 透镜折射 + 色散 + 高光）
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(width = thumbWidth, height = thumbHeight)
                    .then(Modifier.liquidGlassThumb(liquidShape))
            )
        } else {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(if (hyperOS) t.scale(26) else t.scale(20))
                    .shadow(elevation = if (hyperOS) t.scale(1) else t.scale(2), shape = CircleShape)
                    .background(thumbColor, CircleShape)
            )
        }
    }
}
