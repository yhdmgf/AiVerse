package com.aiverse.core.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.LocalLiquidGlassStyle
import com.aiverse.core.theme.semanticColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * 液态玻璃档的真实背景采样（Kyant Backdrop）：
 * 由容器用 [layerBackdropIf] 把自身内容录进 [LayerBackdrop]，玻璃表面再用 [liquidGlassCard] /
 * [liquidGlassTopBar] 采样这一层，在 GPU 上做模糊、透镜折射与高光，得到与 Kyant0/AndroidLiquidGlass
 * 一致的「真液态玻璃」效果，而不是靠色罩假装的半透明磨砂。
 */
val LocalLiquidBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** 卡片：模糊 + 透镜折射 + 色散 + 高光 + 轻阴影，可复用的液态玻璃卡面参数。 */
private val LiquidCardBlur = 10.dp
private val LiquidCardRefractionHeight = 16.dp
private val LiquidCardRefractionAmount = 32.dp

/** 顶栏/抽屉：只做模糊 + 色调增强 + 玻璃色罩，保持文字清晰可读。 */
private val LiquidTopBarBlur = 18.dp

/** 当前设备是否支持 Backdrop 的真实渲染（RenderEffect 需要 Android 12+）。 */
val isLiquidBackdropSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** 当前是否真正走液态玻璃 Backdrop 渲染：液态玻璃主题且设备支持 RenderEffect。 */
@Composable
fun liquidGlassActive(): Boolean = LocalLiquidGlassStyle.current && isLiquidBackdropSupported

/** 液态玻璃主题下把内容录进 [backdrop] 供上层玻璃表面采样；其余情况原样返回。 */
fun Modifier.layerBackdropIf(backdrop: LayerBackdrop?, enabled: Boolean): Modifier =
    if (backdrop != null && enabled) this.layerBackdrop(backdrop) else this

/** 建一层供液态玻璃采样的 [LayerBackdrop]（内部持有 GraphicsLayer）。 */
@Composable
fun rememberLiquidBackdrop(): LayerBackdrop = rememberLayerBackdrop()

/**
 * 液态玻璃主题下的分组卡片/侧栏卡片表面：采样 [LocalLiquidBackdrop] 里记录的身后内容，
 * 做真实模糊、透镜折射（带色散）与高光描边；无可用底图或旧版本设备时回落旧的半透明磨砂卡面。
 */
@Composable
fun Modifier.liquidGlassCard(shape: Shape): Modifier {
    if (!LocalLiquidGlassStyle.current) return this
    val backdrop = LocalLiquidBackdrop.current
    if (backdrop == null || !isLiquidBackdropSupported) return this.liquidGlassSurface(shape)
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val surface = if (light) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color(0xFF0C131F).copy(alpha = 0.30f)
    }
    val cornerBased = shape is CornerBasedShape
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(LiquidCardBlur.toPx())
            // lens 的 SDF 折射只支持圆角矩形形状；其他形状（极少见的自定义主题形状）只做模糊 + 高光。
            if (cornerBased) {
                lens(
                    refractionHeight = LiquidCardRefractionHeight.toPx(),
                    refractionAmount = LiquidCardRefractionAmount.toPx(),
                    chromaticAberration = true
                )
            }
        },
        highlight = { Highlight.Default },
        shadow = { Shadow.Default },
        onDrawSurface = { drawRect(surface) }
    )
}

/**
 * 液态玻璃主题下的顶栏/抽屉整面板：采样 [backdrop]（默认 [LocalLiquidBackdrop]）做模糊 + 色调增强，
 * 叠一层半透明玻璃色罩并带高光发丝线；无可用 backdrop 时回退旧的强色罩顶栏底板。
 */
@Composable
fun Modifier.liquidGlassTopBar(
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    shape: Shape = RectangleShape
): Modifier {
    if (!LocalLiquidGlassStyle.current) return this
    if (backdrop == null || !isLiquidBackdropSupported) return this.glassTopBarSurface(strong = true)
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val surface = if (light) {
        Color.White.copy(alpha = 0.32f)
    } else {
        Color(0xFF0A1220).copy(alpha = 0.38f)
    }
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(LiquidTopBarBlur.toPx())
        },
        highlight = { Highlight.Default },
        shadow = null,
        onDrawSurface = { drawRect(surface) }
    )
}

/**
 * 液态玻璃档的默认页底：纯色页面底色上叠几团主题色柔和光斑。
 * 设置页这类没有背景图、也没有滚动内容垫底的静态页面，卡片与顶栏背后必须有颜色起伏，
 * 模糊 / 透镜折射才看得出来（纯色底怎么折射都是纯色）。
 */
@Composable
fun LiquidGlassWallpaper(modifier: Modifier = Modifier, drawBase: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() <= 0.5f
    val base = scheme.background
    val primary = scheme.primary
    val secondary = scheme.secondary
    val tertiary = scheme.tertiary
    Canvas(modifier = modifier) {
        if (drawBase) drawRect(base)
        fun orb(color: Color, cx: Float, cy: Float, radiusFraction: Float, alpha: Float) {
            val center = Offset(size.width * cx, size.height * cy)
            val radius = maxOf(size.width, size.height) * radiusFraction
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to color.copy(alpha = alpha),
                        0.55f to color.copy(alpha = alpha * 0.45f),
                        1f to color.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }
        // 叠在用户背景图上时略收一点强度，保留原图观感又能让顶栏、卡片采到颜色起伏。
        val k = if (drawBase) 1f else 0.78f
        orb(primary, 0.88f, 0.04f, 0.60f, (if (dark) 0.55f else 0.42f) * k)
        orb(secondary, 0.04f, 0.32f, 0.55f, (if (dark) 0.42f else 0.36f) * k)
        orb(Color(0xFF7C5CFF), 0.90f, 0.62f, 0.55f, (if (dark) 0.42f else 0.28f) * k)
        orb(tertiary, 0.14f, 0.92f, 0.50f, (if (dark) 0.32f else 0.26f) * k)
    }
}


/**
 * 设置类子页（子代理 / 提示词 / 技能 / 角色 / 供应商 / 备份 / 远程服务器等）的液态玻璃外壳：
 * 液态档铺「页面底色 + 主题光斑」采样层并供 [liquidGlassTopBar] 与 [liquidGlassCard] 采样；
 * 非液态档不额外绘制任何东西，content 仍用自己的不透明底色，保持原观感。
 */
@Composable
fun LiquidGlassPageHost(
    modifier: Modifier = Modifier,
    content: @Composable (liquidGlass: Boolean) -> Unit
) {
    val liquidGlass = liquidGlassActive()
    val backdrop = rememberLiquidBackdrop()
    Box(modifier = modifier.fillMaxSize()) {
        if (liquidGlass) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdropIf(backdrop, true)
                    .background(MaterialTheme.semanticColors.pageBackground)
            ) {
                LiquidGlassWallpaper(modifier = Modifier.fillMaxSize(), drawBase = false)
            }
        }
        CompositionLocalProvider(LocalLiquidBackdrop provides if (liquidGlass) backdrop else null) {
            content(liquidGlass)
        }
    }
}
