package com.aiverse.core.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.compose.rememberAsyncImagePainter
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import compose.icons.FeatherIcons
import compose.icons.feathericons.ChevronLeft
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.Image
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 图片来源。
 *
 * 刻意做成值类型而不是「每个调用点自带一个 suspend 加载 lambda」：值类型 equals 稳定，可以直接
 * 当 [produceState] 的 key；lambda 那种写法会把待发送附件最大 5MB 的 base64 字符串一直攥在手里，
 * 附件都发出去、内存里那份已经清空了，查看器还在替它续命。
 */
sealed interface ImageSource {
    /** 宿主本地文件绝对路径，可以直接解码。 */
    data class LocalFile(val path: String) : ImageSource

    /** AI 视角的容器 / 远程路径，需要先经文件访问抽象落到宿主文件。 */
    data class ContainerPath(val path: String) : ImageSource

    /** 内存里的 base64 图片数据。 */
    data class Base64(val data: String) : ImageSource

    /**
     * 网络图片 URL（如 GitHub user-attachments，`https://github.com/user-attachments/assets/...`）。
     * 查看器加载器（如 [com.aiverse.feature.agent.presentation.component.chatImageLoader]）负责
     * 下载并采样解码；GitHub 该域名图片无需鉴权，直接下载即可。
     */
    data class Url(val url: String) : ImageSource
}

private val PREVIEWABLE_IMAGE_EXTS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg")

/** 文件名是否是可预览图片（按扩展名判断，不区分大小写）。 */
fun isPreviewableImagePath(path: String): Boolean {
    val name = path.substringAfterLast('/').substringAfterLast('\\')
    val ext = name.substringAfterLast('.', missingDelimiterValue = "").lowercase()
    return ext in PREVIEWABLE_IMAGE_EXTS
}

/** 画廊中的单张图片。 */
@Immutable
data class ImageViewerItem(
    /** 按顺序尝试的来源，前一个拿不到就退到下一个。 */
    val sources: List<ImageSource>,
    /** 无障碍描述与失败提示用，通常是文件名；留空则回退到「图片预览」。 */
    val title: String = ""
)

/**
 * 一次查看请求，支持单图与画廊两种形态。
 *
 * 单图仍可用 `ImageViewerRequest(sources = ..., title = ...)` 构造；多图通过 [items] +
 * [initialIndex] 传入，查看器提供左右切换与「当前 / 总数」序号。每张图的 [ImageViewerItem.sources]
 * 按顺序尝试，前一个拿不到就退到下一个 —— 远程 SSH 模式下已发送附件记的 `localPath` 是
 * `createTempFile` + `deleteOnExit` 的临时文件，进程重启或缓存被清掉后就没了，必须能退回容器路径重新拉一次。
 */
@Immutable
data class ImageViewerRequest(
    val items: List<ImageViewerItem>,
    val initialIndex: Int = 0,
    /** 打开来源：文件树打开时顶部栏换成返回箭头 + 三点菜单入口；默认 null = 聊天 / Markdown 旧行为。 */
    val origin: ViewerOrigin? = null
) {
    constructor(
        sources: List<ImageSource>,
        title: String = "",
        origin: ViewerOrigin? = null
    ) : this(
        items = listOf(ImageViewerItem(sources = sources, title = title)),
        initialIndex = 0,
        origin = origin
    )

    /** 当前打开那一项的来源，兼容只关心单图的旧调用点。 */
    val sources: List<ImageSource>
        get() = items.getOrNull(startIndex)?.sources.orEmpty()

    /** 当前打开那一项的标题，兼容旧调用点。 */
    val title: String
        get() = items.getOrNull(startIndex)?.title.orEmpty()

    /** 起始页：越界时夹回有效范围，空列表时返回 0。 */
    val startIndex: Int
        get() = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))

    /** 把多图画廊收窄成指定页的单图请求，供文件操作菜单等只认当前项的宿主使用。 */
    fun requestAt(index: Int): ImageViewerRequest {
        val item = items.getOrNull(index) ?: return this
        return copy(items = listOf(item), initialIndex = 0)
    }
}

/** 打开全屏查看器的句柄：调用方只管 show，不关心加载与手势。 */
@Stable
fun interface ImageViewer {
    fun show(request: ImageViewerRequest)
}

/**
 * 默认是空实现：没挂 [ImageViewerHost] 的组合树里点图片静默无反应，不会崩。
 *
 * 与 `LocalMarkdownImageTransformer` 同一套路 —— 用 CompositionLocal 而不是一路加回调参数，
 * 否则 `AgentMessageItem` / `ChatInputBar` 这些中间层都要为了转发一个 lambda 改签名。
 */
val LocalImageViewer = staticCompositionLocalOf<ImageViewer> { ImageViewer { } }

@Stable
class ImageViewerState : ImageViewer {
    var request by mutableStateOf<ImageViewerRequest?>(null)
        private set

    override fun show(request: ImageViewerRequest) {
        this.request = request
    }

    fun dismiss() {
        request = null
    }
}

@Composable
fun rememberImageViewerState(): ImageViewerState = remember { ImageViewerState() }

private sealed interface ViewerLoad {
    object Loading : ViewerLoad
    object Failed : ViewerLoad
    data class Ready(val bitmap: ImageBitmap, val isMotionPhoto: Boolean = false) : ViewerLoad

    /** 动图（GIF / 动图 WebP）：交 Coil [androidx.compose.ui.graphics.painter.Painter] 逐帧播放。 */
    data class ReadyAnimated(val painter: Painter) : ViewerLoad
}

/** 静态解码的阶段：Loading 期间只转圈，只有确认解不出来才是 Failed。 */
private sealed interface DecodePhase {
    data object Loading : DecodePhase
    data object Failed : DecodePhase
    data class Ready(val bitmap: ImageBitmap) : DecodePhase
}

/**
 * 加载前的快速探查结果，用于把动图与动态照片从静态位图里分出来。
 *
 * 探查只在宿主提供了 [ImageViewerHost.peek] 时发生；默认 null 表示“无从判断”，
 * 直接走原有静态解码链路，行为与引入本功能前一致。
 */
sealed interface ViewerPeek {
    /** 命中动图，[model] 是已落到宿主的本地文件 / 远程 URL / base64，交 Coil 逐帧播放。 */
    data class Animated(val model: Any) : ViewerPeek

    /** 静态图，但带动态照片（Motion Photo）标记，查看器会打角标。 */
    object StaticMotionPhoto : ViewerPeek
}

/**
 * 探查阶段：把「还没跑完」与「跑完了、结果是 X」显式分开。
 *
 * 探查是异步的，若只拿结果本身（[ViewerPeek]?）当状态，初始 null 与「跑完但既非动图也非动态照片」
 * 无法区分，容易在解码完成前把静态图误判成 Failed。用阶段枚举后，「是否已探查完」直接由
 * 「阶段 != [ProbePhase.Loading]」派生，不再需要一个会提前置位的独立 flag。
 */
private sealed interface ProbePhase {
    /** 探查尚未返回（或本轮没有 peek，无从判断）。 */
    data object Loading : ProbePhase

    /** 探查已跑完，[peek] 是结果（null = 既非动图也非动态照片，走静态解码）。 */
    data class Done(val peek: ViewerPeek?) : ProbePhase
}

/**
 * 全屏图片查看器宿主。挂在组合树里任意位置即可 —— [Dialog] 是独立 window，不占父布局尺寸。
 *
 * 用 Dialog 而不是组合内的 overlay Box，三条硬理由：
 * 1. `MainActivity` 把全局背景水印画在 `AppNavigation()` **之后**，overlay 会被那张水印叠在大图上；
 * 2. 平板双栏下聊天面板只占半屏，overlay 只能盖住聊天列，盖不满整屏；
 * 3. Dialog 自带返回键关闭，且窗口有焦点，优先级天然高于既有的「收侧栏 / 收右栏」BackHandler，
 *    不用去推敲它们的相对顺序。
 *
 * @param load 把 [ImageSource] 解成位图；实现方自行切 IO 线程，返回 null 表示这个来源拿不到。
 * @param peek 加载前的快速探查（可选）。实现方自行切 IO，命中动图返回 [ViewerPeek.Animated]
 *   交 Coil 逐帧播放，命中动态照片返回 [ViewerPeek.StaticMotionPhoto] 好打角标，其余返回 null
 *   走原有静态解码。不传则完全保持旧行为。
 * @param actions 文件操作菜单 slot（可选，仅 feature 层注入）。仅当请求 [ImageViewerRequest.origin]
 *   为 [ViewerOrigin.FILE_TREE] 且本参数非 null 时，右上三点才弹出它；参数形如
 *   `(request, onDismissViewer) -> Unit`，宿主内部自行弹 [AdaptiveModalBottomSheet] 并复用自身的
 *   文件操作回调。core 不感知 feature，不传或 origin 非 FILE_TREE 时点三点为 no-op，行为与旧版一致。
 */
@Composable
fun ImageViewerHost(
    state: ImageViewerState,
    load: suspend (ImageSource) -> ImageBitmap?,
    peek: (suspend (ImageSource) -> ViewerPeek?)? = null,
    actions: (@Composable (request: ImageViewerRequest, onDismissViewer: () -> Unit) -> Unit)? = null
) {
    val request = state.request ?: return
    val items = request.items
    val lastIndex = items.lastIndex.coerceAtLeast(0)
    var pageIndex by remember(request) {
        mutableIntStateOf(request.initialIndex.coerceIn(0, lastIndex))
    }
    val currentPage = pageIndex.coerceIn(0, lastIndex)
    val currentItem = items.getOrNull(currentPage) ?: ImageViewerItem(emptyList())
    val hasGallery = items.size > 1

    ViewerDialog(
        onDismissRequest = state::dismiss,
        properties = DialogProperties(
            // 不设则 dialog window 是 WRAP_CONTENT，内容铺不满屏
            usePlatformDefaultWidth = false,
            // 不设则内容被系统栏 inset 挤进安全区，黑底在状态栏处断开、露出后面的聊天界面
            decorFitsSystemWindows = false
        )
    ) {
        // 浅色主题下系统栏图标是深色，压在黑底上看不见。dialog 有自己的 window，单独调它的图标色。
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // 媒体查看器背板刻意不随主题走：浅色模式下也该是近黑，做成语义色反而是错的
                .background(Color.Black.copy(alpha = BACKDROP_ALPHA))
        ) {
            key(currentPage) {
                ViewerPage(
                    item = currentItem,
                    load = load,
                    peek = peek,
                    onTap = state::dismiss,
                    onSwipeLeft = if (hasGallery) {
                        { if (currentPage < lastIndex) pageIndex = currentPage + 1 }
                    } else null,
                    onSwipeRight = if (hasGallery) {
                        { if (currentPage > 0) pageIndex = currentPage - 1 }
                    } else null
                )
            }

            // 文件树来源：顶部栏换成返回箭头（左）+ 三点（右），点三点弹出宿主注入的文件操作菜单。
            // 聊天 / Markdown（origin != FILE_TREE）保持旧行为：仅右上 × 关闭、无菜单。图片无顶部标题。
            val isFileTree = request.origin == ViewerOrigin.FILE_TREE
            var actionsNonce by remember { mutableIntStateOf(0) }
            ViewerHeader(
                isFileTree = isFileTree,
                title = "",
                onDismiss = state::dismiss,
                onMore = { actionsNonce++ }
            )
            // 每次点三点换一个 key，强制下方 slot 重新组合，重置其内部 sheet 的可见态以便再次打开。
            // key 只能带 actionsNonce：带 currentPage 会在切页时重建 slot，把已关闭的 sheet 重置回可见（issue #784）。
            // actions == null（core 内兜底）或 origin != FILE_TREE 时不组合任何东西 —— 点三点 no-op。
            if (isFileTree && actions != null && actionsNonce > 0) {
                val currentRequest = remember(request, currentPage) { request.requestAt(currentPage) }
                key(actionsNonce) {
                    actions(currentRequest, state::dismiss)
                }
            }

            if (hasGallery) {
                GalleryControls(
                    current = currentPage,
                    total = items.size,
                    onPrevious = { if (currentPage > 0) pageIndex = currentPage - 1 },
                    onNext = { if (currentPage < lastIndex) pageIndex = currentPage + 1 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = Spacing.lg)
                )
            }
        }
    }
}

/**
 * 画廊的当前页。按页 `key` 重建后重新探查 / 解码；缺失文件不跳过，仍渲染失败占位并保留序号，
 * 因此左右切换和底部按钮在加载失败页上依然可用。
 */
@Composable
private fun ViewerPage(
    item: ImageViewerItem,
    load: suspend (ImageSource) -> ImageBitmap?,
    peek: (suspend (ImageSource) -> ViewerPeek?)?,
    onTap: () -> Unit,
    onSwipeLeft: (() -> Unit)?,
    onSwipeRight: (() -> Unit)?
) {
    val currentPeek by rememberUpdatedState(peek)
    val probePhase by produceState<ProbePhase>(ProbePhase.Loading, item) {
        value = ProbePhase.Done(
            currentPeek?.let { probe -> item.sources.firstNotNullOfOrNull { probe(it) } }
        )
    }
    val phase = probePhase
    val loadState = if (phase is ProbePhase.Done && phase.peek is ViewerPeek.Animated) {
        ViewerLoad.ReadyAnimated(rememberAsyncImagePainter(model = (phase.peek as ViewerPeek.Animated).model))
    } else {
        val isMotionPhoto = phase is ProbePhase.Done && phase.peek is ViewerPeek.StaticMotionPhoto
        val currentLoad by rememberUpdatedState(load)
        val decode by produceState<DecodePhase>(DecodePhase.Loading, item) {
            value = DecodePhase.Loading
            var bitmap: ImageBitmap? = null
            repeat(DECODE_ATTEMPTS) { attempt ->
                bitmap = item.sources.firstNotNullOfOrNull { currentLoad(it) }
                if (bitmap == null && attempt < DECODE_ATTEMPTS - 1) delay(DECODE_RETRY_DELAY_MS)
            }
            val decodedBitmap = bitmap
            value = if (decodedBitmap == null) {
                DecodePhase.Failed
            } else {
                DecodePhase.Ready(decodedBitmap)
            }
        }
        when (val decoded = decode) {
            DecodePhase.Loading -> ViewerLoad.Loading
            DecodePhase.Failed -> ViewerLoad.Failed
            is DecodePhase.Ready -> ViewerLoad.Ready(decoded.bitmap, isMotionPhoto = isMotionPhoto)
        }
    }
    val description = item.title.ifBlank { stringResource(R.string.common_image_preview) }
    val supportsSwipe = onSwipeLeft != null || onSwipeRight != null
    val nonImageGestureModifier = if (supportsSwipe) {
        Modifier
            .fillMaxSize()
            .pointerInput(item, onSwipeLeft, onSwipeRight) {
                var dragTotal = 0f
                val threshold = SWIPE_THRESHOLD.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { dragTotal = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragTotal += dragAmount
                    },
                    onDragEnd = {
                        if (abs(dragTotal) >= threshold) {
                            if (dragTotal < 0f) onSwipeLeft?.invoke() else onSwipeRight?.invoke()
                        }
                    },
                    onDragCancel = { dragTotal = 0f }
                )
            }
    } else {
        Modifier.fillMaxSize()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val loaded = loadState) {
            ViewerLoad.Loading -> Box(modifier = nonImageGestureModifier) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            ViewerLoad.Failed -> Box(
                modifier = nonImageGestureModifier
                    .then(
                        if (supportsSwipe) Modifier else Modifier.clickable(onClick = onTap)
                    )
            ) {
                LoadFailedPlaceholder(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(Spacing.lg)
                )
            }

            is ViewerLoad.Ready -> ZoomableImage(
                bitmap = loaded.bitmap,
                contentDescription = description,
                onTap = onTap,
                onSwipeLeft = onSwipeLeft,
                onSwipeRight = onSwipeRight,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            )

            is ViewerLoad.ReadyAnimated -> ZoomableImage(
                painter = loaded.painter,
                contentDescription = description,
                onTap = onTap,
                onSwipeLeft = onSwipeLeft,
                onSwipeRight = onSwipeRight,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            )
        }

        // 动态照片（Motion Photo）角标：至少标识，与右上角 × 对称放在左上角。
        if (loadState is ViewerLoad.Ready && loadState.isMotionPhoto) {
            MotionPhotoBadge(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .systemBarsPadding()
                    .padding(Spacing.sm)
            )
        }
    }
}

/** 画廊底部居中控制条：上一张 / 当前序号 / 下一张。 */
@Composable
private fun GalleryControls(
    current: Int,
    total: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalUIDensityTokens.current
    val hasPrevious = current > 0
    val hasNext = current < total - 1
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(Radius.pill),
        color = Color.Black.copy(alpha = CONTROL_BACKDROP_ALPHA),
        contentColor = Color.White
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Spacing.xs)
        ) {
            IconButton(
                onClick = onPrevious,
                enabled = hasPrevious,
                modifier = Modifier.size(tokens.touchTarget)
            ) {
                Icon(
                    imageVector = FeatherIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.viewer_image_prev),
                    tint = Color.White.copy(alpha = if (hasPrevious) 1f else 0.3f)
                )
            }
            Text(
                text = stringResource(R.string.viewer_image_counter, current + 1, total),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = Spacing.sm)
            )
            IconButton(
                onClick = onNext,
                enabled = hasNext,
                modifier = Modifier.size(tokens.touchTarget)
            ) {
                Icon(
                    imageVector = FeatherIcons.ChevronRight,
                    contentDescription = stringResource(R.string.viewer_image_next),
                    tint = Color.White.copy(alpha = if (hasNext) 1f else 0.3f)
                )
            }
        }
    }
}

/** 动态照片（Motion Photo）角标：半透明背板 + 白字，不写死颜色魔数，圆角走 [Radius.sm]。 */
@Composable
private fun MotionPhotoBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(Radius.sm),
        color = Color.Black.copy(alpha = BADGE_BACKDROP_ALPHA),
        contentColor = Color.White
    ) {
        Text(
            text = stringResource(R.string.viewer_motion_photo),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs)
        )
    }
}

@Composable
private fun LoadFailedPlaceholder(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Icon(
            imageVector = FeatherIcons.Image,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(40.dp)
        )
        Text(
            text = stringResource(R.string.common_image_load_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f)
        )
    }
}

/** 静态解码最多试几次、每次间隔多久：覆盖「文件刚写完还没 flush 完」的极短窗口。 */
private const val DECODE_ATTEMPTS = 6
private const val DECODE_RETRY_DELAY_MS = 120L

/** 背板不透明度。Compose 的 Dialog 本身还会给 window 加一层 dim，这里不必给满。 */
private const val BACKDROP_ALPHA = 0.92f

/** 动态照片角标背板不透明度：比背板略深，让白字在亮图上也读得清。 */
private const val BADGE_BACKDROP_ALPHA = 0.6f

/** 画廊底部控制条背板不透明度。 */
private const val CONTROL_BACKDROP_ALPHA = 0.62f

/** 未放大时横向滑动超过该距离才翻页，避免轻微抖动误触。 */
private val SWIPE_THRESHOLD = 56.dp

private const val MIN_SCALE = 1f

/**
 * 缩放上限的下界。超长图按 Fit 铺进屏幕后本身就已经很小，只给 5 倍根本看不清细节，
 * 所以实际上限另取「能放大到 1:1 解码像素」的值，见 [ZoomableImage] 里的 maxScale。
 */
private const val MAX_SCALE_FLOOR = 5f

private const val DOUBLE_TAP_SCALE = 2.5f
private const val ZOOM_ANIM_MS = 220

/** 浮点比较容差：判断"是否还处在原始尺寸"。 */
private const val SCALE_EPS = 0.01f

/**
 * 图片按 [ContentScale.Fit] 放进容器后的实际绘制尺寸。
 *
 * 夹位移边界必须按这个尺寸算而不是按容器尺寸算，否则能把图拖进两侧黑边里。
 */
fun fitInside(image: IntSize, container: IntSize): Size {
    if (image.width <= 0 || image.height <= 0 || container.width <= 0 || container.height <= 0) {
        return Size.Zero
    }
    val ratio = minOf(
        container.width.toFloat() / image.width,
        container.height.toFloat() / image.height
    )
    return Size(image.width * ratio, image.height * ratio)
}

/** 单击点落在 Fit 后内容区之外（两侧 / 上下黑边）时为 true；用于「点空白关闭」而非「点正文翻页」。 */
private fun isOutsideContent(tap: Offset, container: IntSize, content: Size): Boolean {
    if (container.width <= 0 || container.height <= 0 || content.width <= 0f || content.height <= 0f) return false
    val insetX = (container.width - content.width) / 2f
    val insetY = (container.height - content.height) / 2f
    return tap.x < insetX || tap.x > container.width - insetX ||
        tap.y < insetY || tap.y > container.height - insetY
}

/** 单轴最大位移：放大后超出容器的部分对半分。没超出则为 0，图钉死在正中，杜绝漂移。 */
fun maxPan(contentPx: Float, containerPx: Float, scale: Float): Float =
    ((contentPx * scale - containerPx) / 2f).coerceAtLeast(0f)

/** 把位移夹回可视范围内。 */
fun clampPan(offset: Offset, content: Size, container: IntSize, scale: Float): Offset {
    val limitX = maxPan(content.width, container.width.toFloat(), scale)
    val limitY = maxPan(content.height, container.height.toFloat(), scale)
    return Offset(offset.x.coerceIn(-limitX, limitX), offset.y.coerceIn(-limitY, limitY))
}

/**
 * 以 [centroid]（容器内坐标）为锚点缩放后的新位移：捏合时手指底下那个像素保持不动。
 *
 * [graphicsLayer] 的 transformOrigin 默认在中心，所以一切以容器中心 [containerCenter] 为原点。
 * 记 v = centroid − containerCenter，内容点 p 的屏幕位置为 `p·scale + offset`；
 * 要让 v 处的内容点在手势后落到 v + pan，解得
 * `newOffset = v + pan − (v − oldOffset)·(newScale / oldScale)`。
 *
 * 两个退化情形可作校验：纯平移（newScale == oldScale）得 `oldOffset + pan`；
 * 以中心纯缩放（v = 0, pan = 0）得 `oldOffset · k`。
 */
fun zoomAround(
    centroid: Offset,
    containerCenter: Offset,
    oldScale: Float,
    newScale: Float,
    oldOffset: Offset,
    pan: Offset
): Offset {
    if (oldScale <= 0f) return oldOffset
    val v = centroid - containerCenter
    return v + pan - (v - oldOffset) * (newScale / oldScale)
}

/**
 * 双指捏合缩放 + 放大后单指拖动 + 双击在原始尺寸与放大之间切换的图片。
 *
 * 缩放与位移全走 [graphicsLayer]，不触发重新布局；边界由 [clampPan] 按 Fit 后的实际绘制尺寸
 * 夹取，所以松手不会漂移、也拖不进黑边。
 *
 * @param onTap 单击回调。仅在未放大时触发 —— 放大看细节时误触一下就关掉太容易了。
 */
@Composable
fun ZoomableImage(
    bitmap: ImageBitmap,
    contentDescription: String?,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onBackgroundTap: (() -> Unit)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    onSwipeRight: (() -> Unit)? = null
) {
    // 包成 BitmapPainter 复用同一套手势 / 缩放内核：intrinsicSize 就是位图像素尺寸，
    // 行为与直接用 bitmap 渲染完全一致（PDF 查看器仍走这个入口）。
    ZoomableImage(
        painter = BitmapPainter(bitmap),
        contentDescription = contentDescription,
        onTap = onTap,
        modifier = modifier,
        onBackgroundTap = onBackgroundTap,
        onSwipeLeft = onSwipeLeft,
        onSwipeRight = onSwipeRight
    )
}

/**
 * [ZoomableImage] 的 Painter 版本：供动图（GIF / 动图 WebP）逐帧播放使用。
 *
 * 渲染层换成 Painter，缩放 / 位移 / 双击 / 单击手势逻辑与位图版完全共用；尺寸按
 * [Painter.intrinsicSize] 算，动图未知尺寸时退化到容器尺寸（Fit 充满）。
 */
@Composable
fun ZoomableImage(
    painter: Painter,
    contentDescription: String?,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onBackgroundTap: (() -> Unit)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    onSwipeRight: (() -> Unit)? = null
) {
    var container by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(MIN_SCALE) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var zoomAnim by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnBackgroundTap by rememberUpdatedState(onBackgroundTap)
    val currentOnSwipeLeft by rememberUpdatedState(onSwipeLeft)
    val currentOnSwipeRight by rememberUpdatedState(onSwipeRight)

    val imageSize = remember(painter) {
        val s = painter.intrinsicSize
        // 动图可能报未就绪 / INFINITE（宽高 <= 0，已覆盖 Size.Unspecified 的 -1），此时交给容器尺寸 Fit 充满。
        if (s.width > 0f && s.height > 0f) {
            IntSize(s.width.toInt(), s.height.toInt())
        } else {
            IntSize.Zero
        }
    }
    val content = remember(imageSize, container) { fitInside(imageSize, container) }
    val center = remember(container) { Offset(container.width / 2f, container.height / 2f) }
    // 上限取「回到 1:1 解码像素」，否则长截图 Fit 之后缩得极小，5 倍也看不清字
    val maxScale = remember(imageSize, content) {
        if (content.width <= 0f) MAX_SCALE_FLOOR else maxOf(MAX_SCALE_FLOOR, imageSize.width / content.width)
    }

    // 旋转屏幕、平板拖动分栏之后容器尺寸变了，旧位移可能越界。AndroidManifest 的 configChanges
    // 含 orientation，Activity 不重建、scale/offset 全部保留，所以必须在这里重新夹一次。
    // 刻意不把 scale 放进 key：那会让每次缩放都走一次重组，白费 graphicsLayer 的好处。
    LaunchedEffect(content, container) {
        offset = clampPan(offset, content, container, scale)
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { container = it }
            // tap 必须写在 transform 之前：同一 modifier 链里越靠后的越深、Main pass 先到。
            // 让 transform 先消费，捏合越过 touchSlop 后 tap 的 waitForUpOrCancellation 才会看到
            // isConsumed 而放弃；顺序写反的话，捏一下就把查看器关了。
            //
            // key 必须带上 imageSize / container：pointerInput 的 key 不变时不会重启已在运行的
            // 手势协程，只换 lambda 引用，于是回调里按值捕获的 content / center / maxScale 会一直
            // 停在旧尺寸上——旋转屏幕后就用错的中心点缩放、按错的边界夹位移。
            .pointerInput(imageSize, container) {
                detectTapGestures(
                    onTap = { tap ->
                        if (scale > MIN_SCALE + SCALE_EPS) return@detectTapGestures
                        // 未放大时的单击语义交给宿主定：图片查看器点哪都关，PDF 查看器只点内容区外的
                        // 空白（Fit 后两侧黑边）才关，点正文翻页。
                        val hit = currentOnBackgroundTap != null && isOutsideContent(tap, container, content)
                        if (hit) currentOnBackgroundTap?.invoke() else currentOnTap()
                    },
                    onDoubleTap = { tap ->
                        val from = scale
                        val to = if (from > MIN_SCALE + SCALE_EPS) {
                            MIN_SCALE
                        } else {
                            minOf(DOUBLE_TAP_SCALE, maxScale)
                        }
                        val fromOffset = offset
                        val toOffset = if (to <= MIN_SCALE + SCALE_EPS) {
                            Offset.Zero
                        } else {
                            clampPan(
                                zoomAround(tap, center, from, to, fromOffset, Offset.Zero),
                                content,
                                container,
                                to
                            )
                        }
                        zoomAnim?.cancel()
                        zoomAnim = scope.launch {
                            animate(0f, 1f, animationSpec = tween(ZOOM_ANIM_MS)) { fraction, _ ->
                                scale = from + (to - from) * fraction
                                offset = lerp(fromOffset, toOffset, fraction)
                            }
                        }
                    }
                )
            }
            .pointerInput(imageSize, container) {
                // 统一处理单指拖动与双指缩放：未放大时水平拖动用于画廊翻页，放大后单指拖动看细节；
                // 不能拆成 detectTransformGestures + detectHorizontalDragGestures 两个检测器 —— 前者
                // 在未放大时也会消费单指拖动，后者永远收不到。
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    var previousCentroid = firstDown.position
                    var previousDistance: Float? = null
                    var previousPointerCount = 1
                    var totalDx = 0f
                    var totalDy = 0f
                    var dragging = false
                    var hadMultiTouch = false
                    val swipeThreshold = SWIPE_THRESHOLD.toPx()

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        val count = pressed.size
                        if (count >= 2) {
                            hadMultiTouch = true
                            dragging = true
                            var sumX = 0f
                            var sumY = 0f
                            pressed.forEach { sumX += it.position.x; sumY += it.position.y }
                            val centroid = Offset(sumX / count, sumY / count)
                            val distance = (pressed[0].position - pressed[1].position).getDistance()
                            if (previousPointerCount >= 2) {
                                val prevDistance = previousDistance
                                if (prevDistance != null && prevDistance > 0f) {
                                    val zoomChange = if (distance > 0f) distance / prevDistance else 1f
                                    val pan = centroid - previousCentroid
                                    zoomAnim?.cancel()
                                    val from = scale
                                    val to = (from * zoomChange).coerceIn(MIN_SCALE, maxScale)
                                    val moved = zoomAround(centroid, center, from, to, offset, pan)
                                    scale = to
                                    offset = clampPan(moved, content, container, to)
                                }
                            }
                            previousCentroid = centroid
                            previousDistance = distance
                            pressed.forEach { it.consume() }
                        } else {
                            val change = pressed.first()
                            if (previousPointerCount >= 2) {
                                // 双指抬起一根后手指位置会跳变，重置基准，不当作拖动或翻页。
                                previousCentroid = change.position
                                previousDistance = null
                                change.consume()
                            } else {
                                val dx = change.position.x - previousCentroid.x
                                val dy = change.position.y - previousCentroid.y
                                previousCentroid = change.position
                                previousDistance = null
                                if (scale > MIN_SCALE + SCALE_EPS) {
                                    if (dx != 0f || dy != 0f) {
                                        zoomAnim?.cancel()
                                        offset = clampPan(offset + Offset(dx, dy), content, container, scale)
                                        change.consume()
                                        dragging = true
                                    }
                                } else if (!hadMultiTouch) {
                                    totalDx += dx
                                    totalDy += dy
                                    if (!dragging && (abs(totalDx) > viewConfiguration.touchSlop ||
                                            abs(totalDy) > viewConfiguration.touchSlop)
                                    ) {
                                        dragging = true
                                    }
                                    if (dragging) change.consume()
                                } else {
                                    change.consume()
                                }
                            }
                        }
                        previousPointerCount = count
                    }

                    if (!hadMultiTouch && dragging && scale <= MIN_SCALE + SCALE_EPS &&
                        abs(totalDx) >= swipeThreshold && abs(totalDx) > abs(totalDy)
                    ) {
                        if (totalDx < 0f) currentOnSwipeLeft?.invoke() else currentOnSwipeRight?.invoke()
                    }
                }
            }
    ) {
        ComposeImage(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}
