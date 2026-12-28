package com.aiverse.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import com.aiverse.core.ui.AppSlider as Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import com.aiverse.core.theme.LocalLiquidGlassStyle
import com.aiverse.core.theme.LocalUIDensityTokens
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.roundToInt

/**
 * 液态玻璃档的胶囊滑块（开关滑块 / 滑块滑钮共用）：
 * 有采样层时在 GPU 上对被采样内容做模糊、透镜折射（带色散）与高光描边，观感同 Kyant 液态玻璃；
 * 没有采样层（弹层窗口等）或低版本设备回退到半透明 + 白色描边的玻璃胶囊，非液态档不参与。
 */
@Composable
fun Modifier.liquidGlassThumb(
    shape: Shape = RoundedCornerShape(50),
    tintAlphaScale: Float = 1f
): Modifier {
    if (!LocalLiquidGlassStyle.current) return this
    val t = LocalUIDensityTokens.current
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val backdrop = LocalLiquidBackdrop.current
    val tint = if (light) {
        Color.White.copy(alpha = (0.62f * tintAlphaScale).coerceIn(0f, 1f))
    } else {
        Color(0xFFE8F1FF).copy(alpha = (0.42f * tintAlphaScale).coerceIn(0f, 1f))
    }
    if (backdrop != null && isLiquidBackdropSupported) {
        val cornerBased = shape is CornerBasedShape
        return this.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(t.scale(4).toPx())
                if (cornerBased) {
                    lens(
                        refractionHeight = t.scale(8).toPx(),
                        refractionAmount = t.scale(14).toPx(),
                        chromaticAberration = true
                    )
                }
            },
            highlight = { Highlight.Default },
            shadow = { Shadow.Default },
            onDrawSurface = { drawRect(tint) }
        )
    }
    return this
        .shadow(elevation = t.elevationSm, shape = shape)
        .clip(shape)
        .background(tint)
        .border(t.scale(1), Color.White.copy(alpha = 0.55f), shape)
}

/**
 * 全局滑块：非液态玻璃档直接委托 Material3 [Slider]（观感不变）；
 * 液态玻璃档切到 Kyant 风格——胶囊轨道 + 玻璃胶囊滑钮（模糊 + 透镜折射 + 色散 + 高光）。
 * 支持点击跳转与横向拖动，[steps] 与 M3 一致表示中间档位数，拖动结束回调 [onValueChangeFinished]。
 */
@Composable
fun AppSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null
) {
    if (!LocalLiquidGlassStyle.current) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            enabled = enabled,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished
        )
        return
    }
    val t = LocalUIDensityTokens.current
    val primary = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val thumbWidth = t.scale(34)
    val thumbHeight = t.scale(22)
    val trackHeight = t.scale(8)

    fun snap(raw: Float): Float {
        val clamped = raw.coerceIn(valueRange.start, valueRange.endInclusive)
        if (steps <= 0) return clamped
        val step = span / (steps + 1)
        val index = ((clamped - valueRange.start) / step).roundToInt().coerceIn(0, steps + 1)
        return (valueRange.start + index * step).coerceIn(valueRange.start, valueRange.endInclusive)
    }

    BoxWithConstraints(
        modifier = modifier
            .height(t.touchTarget)
            .alpha(if (enabled) 1f else 0.45f)
            .pointerInput(enabled, valueRange, steps) {
                if (!enabled) return@pointerInput
                val thumbPx = thumbWidth.toPx()
                fun valueAt(x: Float): Float {
                    val usable = (size.width - thumbPx).coerceAtLeast(1f)
                    val f = ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
                    return snap(valueRange.start + f * span)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onValueChange(valueAt(down.position.x))
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            onValueChange(snap(valueAt(change.position.x)))
                            onValueChangeFinished?.invoke()
                            break
                        }
                        onValueChange(snap(valueAt(change.position.x)))
                        change.consume()
                    }
                }
            }
    ) {
        val usable: Dp = (maxWidth - thumbWidth).coerceAtLeast(Dp(0f))
        val thumbOffsetX = usable * fraction
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackLeft = thumbWidth.toPx() / 2f
            val trackRight = size.width - trackLeft
            val th = trackHeight.toPx()
            val radius = CornerRadius(th / 2f)
            drawRoundRect(
                color = inactive,
                topLeft = Offset(trackLeft, cy - th / 2f),
                size = Size((trackRight - trackLeft).coerceAtLeast(0f), th),
                cornerRadius = radius
            )
            val fillEnd = trackLeft + fraction * (trackRight - trackLeft)
            if (fillEnd > trackLeft) {
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(trackLeft, cy - th / 2f),
                    size = Size((fillEnd - trackLeft).coerceAtLeast(th), th),
                    cornerRadius = radius
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffsetX)
                .size(width = thumbWidth, height = thumbHeight)
                .then(Modifier.liquidGlassThumb(RoundedCornerShape(50)))
        )
    }
}
