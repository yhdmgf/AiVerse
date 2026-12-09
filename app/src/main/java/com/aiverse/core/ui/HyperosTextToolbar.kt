package com.aiverse.core.ui

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.aiverse.R
import kotlin.math.abs

/** 是否小米 / 红米 / POCO 系 ROM（HyperOS / MIUI）。 */
fun isXiaomiRom(): Boolean {
    val manufacturer = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
    return listOf("xiaomi", "redmi", "poco").any { it in manufacturer }
}

/** 剪贴板里是否有图片（按 mimetype 判定，兼容 content:// 与纯 URI 两种投递方式）。 */
fun ClipboardManager.hasPrimaryImage(): Boolean {
    val clip = primaryClip ?: return false
    val desc = clip.description ?: return false
    for (i in 0 until clip.itemCount) {
        val mime = desc.getMimeType(i) ?: continue
        if (mime.startsWith("image/") && clip.getItemAt(i).uri != null) return true
    }
    return false
}

/** 剪贴板里是否有文本。部分 ROM 同时投递 text 与 uri，这里只要有一项文本即算有。 */
fun ClipboardManager.hasPrimaryText(): Boolean {
    val clip = primaryClip ?: return false
    for (i in 0 until clip.itemCount) {
        val item = clip.getItemAt(i)
        if (!item.text.isNullOrEmpty() || !item.htmlText.isNullOrEmpty()) return true
    }
    return false
}

/** 取剪贴板首段纯文本，取不到返回 null。 */
fun ClipboardManager.primaryText(context: Context): String? {
    val clip = primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return runCatching { clip.getItemAt(0).coerceToText(context)?.toString() }
        .getOrNull()
        ?.takeIf { it.isNotEmpty() }
}

/**
 * HyperOS / MIUI 上替代平台 ActionMode 的纯 Compose 文本工具栏。
 *
 * 背景（issue #466）：Compose 新旧两套文本菜单底层都走 `View.startActionMode(TYPE_FLOATING)`，
 * miuix `FloatingActionMode` 构造 `ActionView` 时在该 ROM 上抛 `ClassCastException`，异常被
 * `DecorViewStubImpl` 吞掉后，弹出的 `PopupWindow` 没有 dismiss 路径，点空白也关不掉。
 *
 * 这里实现 [TextToolbar] 但不调用任何平台 ActionMode：接住 foundation 传来的复制 / 剪切 / 粘贴 /
 * 全选回调与选区矩形，改由 [HyperosTextContextMenu] 自绘浮层展示，全程不经手 miuix。
 */
class HyperosTextToolbar : TextToolbar {

    /** 菜单是否可见。 */
    var menuVisible by mutableStateOf(false)
        private set

    /** 选区在全局坐标系中的矩形，供菜单定位使用。 */
    var anchorRect by mutableStateOf(Rect.Zero)
        private set

    private var onCopy: (() -> Unit)? = null
    private var onCut: (() -> Unit)? = null
    private var onPaste: (() -> Unit)? = null
    private var onSelectAll: (() -> Unit)? = null

    /**
     * 用户主动收起时记录的选区；同一选区后续因重排再来的 [showMenu] 请求直接忽略，
     * 避免粘贴图片 / 追加附件 / 打预览抽屉等重排把已收起的菜单再顶回来（#475）。
     */
    private var suppressedRect: Rect? = null

    override val status: TextToolbarStatus
        // 抑制期间仍报 Shown：foundation 据此认为工具栏在，选区撤销时才会回调 [hide] 解除抑制。
        get() = if (menuVisible || suppressedRect != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        val suppressed = suppressedRect
        if (suppressed != null && sameSelection(rect, suppressed)) {
            // 同一选区的重复弹出请求（重排触发）：保持收起，不刷新浮层与回调。
            return
        }
        // 新选区：解除抑制，正常弹出。
        suppressedRect = null
        anchorRect = rect
        onCopy = onCopyRequested
        onCut = onCutRequested
        onPaste = onPasteRequested
        onSelectAll = onSelectAllRequested
        menuVisible = true
    }

    override fun hide() {
        // foundation 撤销选区：解除主动收起抑制。
        suppressedRect = null
        menuVisible = false
        onCopy = null
        onCut = null
        onPaste = null
        onSelectAll = null
    }

    /**
     * 用户主动收起（点空白 / 点菜单项）：记下当前选区做抑制，后续同一选区的重排不再弹回；
     * 与 [hide] 的区别是保留抑制位，等 foundation 撤销选区或换选区后再解除。
     */
    internal fun dismiss() {
        suppressedRect = if (anchorRect.width > 0f) anchorRect else null
        menuVisible = false
        onCopy = null
        onCut = null
        onPaste = null
        onSelectAll = null
    }

    private fun sameSelection(a: Rect, b: Rect): Boolean {
        val tol = 2f
        return abs(a.left - b.left) <= tol &&
            abs(a.top - b.top) <= tol &&
            abs(a.right - b.right) <= tol &&
            abs(a.bottom - b.bottom) <= tol
    }

    internal fun copy() = onCopy?.invoke()
    internal fun cut() = onCut?.invoke()
    internal fun paste() = onPaste?.invoke()
    internal fun selectAll() = onSelectAll?.invoke()

    internal val canCopy: Boolean get() = onCopy != null
    internal val canCut: Boolean get() = onCut != null
    internal val canPaste: Boolean get() = onPaste != null
    internal val canSelectAll: Boolean get() = onSelectAll != null
}

/** 跨重组保留上次水平位置，用来做位置迟滞，避免选区微动就让菜单左右跳。 */
private class AnchoredX {
    var lastX: Int? = null
}

/**
 * 自绘长按文本菜单。仅在 [HyperosTextToolbar.menuVisible] 时弹出，是普通 Compose 浮层，
 * 不创建平台 ActionMode / miuix 工具栏。
 *
 * @param clipboardHasText 剪贴板是否有文本；foundation 在剪贴板被图片占据时不会给 onPaste 回调，
 *   这里据实补一个「粘贴」项，避免手动输入后长按找不到粘贴。
 * @param clipboardHasImage 剪贴板是否有图片；为 true 才展示「粘贴图片」。
 * @param pasteImageLabel 「粘贴图片」项文案。
 * @param onPasteImage 点击「粘贴图片」回调。
 * @param onPasteText 剪贴板有文本但 foundation 未给 onPaste 时的兜底插入回调。
 */
@Composable
fun HyperosTextContextMenu(
    toolbar: HyperosTextToolbar,
    clipboardHasText: Boolean = false,
    clipboardHasImage: Boolean = false,
    pasteImageLabel: String? = null,
    onPasteImage: (() -> Unit)? = null,
    onPasteText: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    if (!toolbar.menuVisible) return

    val density = LocalDensity.current
    // 位置迟滞：锚点移动小于该阈值时不重算，避免菜单跟手左右颤（模仿系统那种「沉」的手感）。
    val hysteresisPx = with(density) { 28.dp.toPx() }
    val anchored = remember { AnchoredX() }

    // 入场动画：系统文本工具栏是淡入 + 轻微放大，这里给足时长做「沉重感」，不做弹跳。
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val menuScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.92f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "hyperosMenuScale"
    )
    val menuAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "hyperosMenuAlpha"
    )
    val menuLift by animateFloatAsState(
        targetValue = if (entered) 0f else 8f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "hyperosMenuLift"
    )

    // 直接用选区矩形（foundation 传入、窗口坐标系）定位：菜单是零尺寸占位，Popup 给出的
    // anchorBounds 不可靠，键盘收起时碰巧贴住输入框，键盘弹出 / 全屏窗口压缩后会飘位（#472）。
    val positionProvider = remember(toolbar.anchorRect, hysteresisPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val anchor = toolbar.anchorRect
                val popupW = popupContentSize.width
                val popupH = popupContentSize.height
                val maxX = (windowSize.width - popupW).coerceAtLeast(0)

                // 水平：前半屏一律贴左缘（不跟选区像素走），文字铺到半屏之后才开始向右让位，
                // 并沿用居中于锚点的行为；两者都夹在窗口内。
                val half = windowSize.width / 2
                val target = if (anchor.left <= half) {
                    0
                } else {
                    (anchor.left.toInt() - popupW / 2).coerceIn(0, maxX)
                }
                val last = anchored.lastX
                val x = if (last != null && abs(target - last) < hysteresisPx.toInt()) {
                    last
                } else {
                    target.also { anchored.lastX = it }
                }

                // 垂直：优先放在选区上方，上方放不下再翻到下方。
                val aboveY = anchor.top.toInt() - popupH
                val belowY = anchor.bottom.toInt()
                val y = if (aboveY >= 0) aboveY else belowY
                    .coerceIn(0, (windowSize.height - popupH).coerceAtLeast(0))

                return IntOffset(x, y)
            }
        }
    }

    val canPasteText = toolbar.canPaste || (clipboardHasText && onPasteText != null)
    val showPasteImage = clipboardHasImage && pasteImageLabel != null && onPasteImage != null

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        // 不可聚焦：浮层不抢宿主窗口焦点，避免宿主失焦触发 foundation 反复 hide/show 菜单（#472 回环）。
        // 回环既已断开，这里放开点击外部关闭：点空白即收起菜单；返回键仍不拦截。
        properties = PopupProperties(
            focusable = false,
            dismissOnClickOutside = true,
            dismissOnBackPress = false
        )
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = menuScale
                    scaleY = menuScale
                    alpha = menuAlpha
                    translationY = -with(density) { menuLift.dp.toPx() }
                }
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            if (toolbar.canCut) {
                MenuRow(stringResource(R.string.common_cut), toolbar::cut, onDismiss)
            }
            if (toolbar.canCopy) {
                MenuRow(stringResource(R.string.common_copy), toolbar::copy, onDismiss)
            }
            if (canPasteText) {
                MenuRow(
                    label = stringResource(R.string.common_paste),
                    onClick = {
                        // foundation 给了回调优先走它（光标处插入、走输入法语义）；
                        // 剪贴板被图片占据时它为空，用自持文本兜底插入。
                        val native = toolbar.canPaste
                        if (native) toolbar.paste() else onPasteText?.invoke()
                    },
                    onDismiss = onDismiss
                )
            }
            if (toolbar.canSelectAll) {
                MenuRow(stringResource(R.string.file_browser_select_all), toolbar::selectAll, onDismiss)
            }
            if (showPasteImage) {
                MenuRow(pasteImageLabel!!, onPasteImage!!, onDismiss)
            }
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .clickable {
                // 先执行动作再关菜单：onDismiss -> hide() 会清空复制/剪切/粘贴/全选回调，
                // 若先 dismiss，动作回调已被置 null，等于空转（#472）。
                onClick()
                onDismiss()
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}
