package com.aiverse.feature.plugins.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.domain.newmodel.PluginSheetHeight

/**
 * 插件页面宿主：设置页、侧栏、顶栏与大屏右栏共用同一套 WebView 与桥接逻辑。
 *
 * 注：[PluginWebPanelScreen] 已由并行子代理落地到本包（同包直接引用）；
 * P3d 页面桥与 WebView 复用已就绪，无需 TODO。
 */
@Composable
fun PluginPageHost(
    page: PluginPage,
    languageTag: String,
    pluginsViewModel: PluginsViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    applySystemBarInsets: Boolean = true,
    context: () -> PluginEntryContext = { PluginEntryContext() },
    onSheetHeight: (Float) -> Unit = {}
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Surface(color = MaterialTheme.colorScheme.background, modifier = modifier.fillMaxSize()) {
        PluginWebPanelScreen(
            page = page,
            onClosePage = onClose,
            bridgeFactory = { post, close ->
                pluginsViewModel.createWebBridge(
                    page = page,
                    pluginVersion = page.pluginVersion,
                    languageTag = languageTag,
                    theme = { if (isDark) "dark" else "light" },
                    onClosePage = close,
                    post = post,
                    pageContext = context,
                    onSheetHeight = onSheetHeight
                )
            },
            modifier = Modifier.fillMaxSize(),
            applySystemBarInsets = applySystemBarInsets,
            entryContext = context,
            workspaceFiles = pluginsViewModel.workspaceFiles,
            fileAccess = pluginsViewModel.fileAccess
        )
    }
}

/**
 * 插件页面外壳容器：按清单声明的形态选择呈现方式。
 *
 * - 缺省（[PluginPage.PRESENTATION_FULLSCREEN]）：全屏模态 [Dialog]，沿用既有聊天页 / 侧栏打开行为；
 * - [PluginPage.PRESENTATION_SHEET]：自适应底部抽屉 [AdaptiveModalBottomSheet]，紧凑屏贴底、宽屏居中，
 *   高度受清单 `sheet` 配置约束（[PluginSheetHeight.mode] 为 fixed 时按 initial 比例固定高度，
 *   content 模式随内容铺开但不超过 max 比例）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginPageShell(
    page: PluginPage,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (onSheetHeight: (Float) -> Unit) -> Unit
) {
    if (!page.isSheet) {
        Dialog(
            onDismissRequest = onClose,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            content {}
        }
        return
    }
    val config = page.sheet
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val maxRatio = config?.max ?: PluginSheetHeight.DEFAULT_MAX
    val initialRatio = config?.initial ?: PluginSheetHeight.DEFAULT_INITIAL
    val fixed = config?.mode == PluginSheetHeight.SHEET_MODE_FIXED
    // content 模式：页面 ready 后经 `sheet.setHeight` 上报一次内容高度比例；
    // 未上报前按 max 比例给上限，上报后收敛到上报高度（不超过 max）。
    var reportedRatio by remember(page.cacheKey) { mutableStateOf<Float?>(null) }
    val heightModifier = when {
        fixed -> Modifier.height(screenHeight * initialRatio)
        reportedRatio != null -> Modifier.height(screenHeight * reportedRatio!!.coerceAtMost(maxRatio))
        else -> Modifier.heightIn(max = screenHeight * maxRatio)
    }
    // WebView 是原生 View，不参与 Compose 的嵌套滚动：内容区的纵向拖拽会被抽屉自身的
    // 拖拽手势吃掉，页面自己滚不动（#530）。因此这里关掉抽屉手势，竖直滑动全部交给 WebView。
    // 关闭只走点遮罩、返回键与页面 aicode.ui.close()；默认拖拽手柄（BottomSheetDefaults.DragHandle）
    // 只负责视觉提示，既不响应拖动也不响应点击，不能当作关闭入口，也不要在这里写「点手柄关闭」。
    // 手势关掉后无法再拖开半展开状态，所以跳过半展开，直接按清单高度展开。
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AdaptiveModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        sheetGesturesEnabled = false
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(heightModifier)
        ) {
            content { ratio -> reportedRatio = ratio }
        }
    }
}
